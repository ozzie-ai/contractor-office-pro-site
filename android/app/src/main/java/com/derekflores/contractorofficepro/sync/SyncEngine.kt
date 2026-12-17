package com.derekflores.contractorofficepro.sync

import android.content.SharedPreferences
import com.derekflores.contractorofficepro.data.LocalStore
import com.derekflores.contractorofficepro.data.Table
import com.derekflores.contractorofficepro.model.Record
import com.derekflores.contractorofficepro.util.AppJson
import com.derekflores.contractorofficepro.util.InstantSerializer
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant

/** Where pull cursors are kept (SharedPreferences in the app, a map in tests). */
interface CursorStore {
    operator fun get(key: String): String?
    operator fun set(key: String, value: String)
}

class PrefsCursorStore(private val prefs: SharedPreferences) : CursorStore {
    override fun get(key: String) = prefs.getString(key, null)
    override fun set(key: String, value: String) = prefs.edit().putString(key, value).apply()
}

/** Moves rows to/from Supabase. Injected so tests can use a fake. */
interface SyncTransport {
    suspend fun upsert(rows: List<JsonObject>, table: String)
    suspend fun update(row: JsonObject, id: String, table: String)
    suspend fun changes(table: String, orgId: String, since: Instant, offset: Int, limit: Int): List<JsonObject>
}

class SupabaseTransport(private val client: SupabaseClient) : SyncTransport {
    override suspend fun upsert(rows: List<JsonObject>, table: String) {
        client.from(table).upsert(rows) { onConflict = "id" }
    }

    override suspend fun update(row: JsonObject, id: String, table: String) {
        client.from(table).update(row) { filter { eq("id", id) } }
    }

    override suspend fun changes(table: String, orgId: String, since: Instant, offset: Int, limit: Int): List<JsonObject> =
        client.from(table).select {
            filter {
                eq("org_id", orgId)
                gt("server_updated_at", InstantSerializer.format(since))
            }
            order("server_updated_at", Order.ASCENDING)
            order("id", Order.ASCENDING)
            range(offset.toLong(), (offset + limit - 1).toLong())
        }.decodeList<JsonObject>()
}

/**
 * Offline-first sync, same rules as the iPhone app (ADR 0001): push dirty rows, pull changes since a cursor
 * (with a 5 s overlap), last write wins by the client's updated_at; the server's trigger drops older writes.
 */
class SyncEngine(
    private val store: LocalStore,
    private val transport: SyncTransport,
    private val orgId: String,
    private val cursors: CursorStore,
    private val scope: CoroutineScope,
) {
    enum class Status { IDLE, SYNCING, OFFLINE, FAILED }

    private class Spec<T : Record>(
        val table: Table<T>,
        val serializer: KSerializer<T>,
        /** organizations/members are created by the create_org_for_user RPC, so they sync with UPDATE only. */
        val updateOnly: Boolean = false,
        val push: Boolean = true,
        /** Marks a pulled row clean, keeping device-only fields from the local copy. */
        val clean: (T, T?) -> T,
    )

    private val specs: List<Spec<*>> = listOf(
        Spec(store.organizations, com.derekflores.contractorofficepro.model.Organization.serializer(), updateOnly = true) { r, _ -> r.copy(needsSync = false) },
        Spec(store.members, com.derekflores.contractorofficepro.model.Member.serializer(), push = false) { r, _ -> r.copy(needsSync = false) },
        Spec(store.clients, com.derekflores.contractorofficepro.model.Client.serializer()) { r, _ -> r.copy(needsSync = false) },
        Spec(store.jobs, com.derekflores.contractorofficepro.model.Job.serializer()) { r, _ -> r.copy(needsSync = false) },
        Spec(store.priceBook, com.derekflores.contractorofficepro.model.PriceBookItem.serializer()) { r, _ -> r.copy(needsSync = false) },
        Spec(store.estimates, com.derekflores.contractorofficepro.model.Estimate.serializer()) { r, _ -> r.copy(needsSync = false) },
        Spec(store.lineItems, com.derekflores.contractorofficepro.model.LineItem.serializer()) { r, _ -> r.copy(needsSync = false) },
        Spec(store.materials, com.derekflores.contractorofficepro.model.MaterialItem.serializer()) { r, _ -> r.copy(needsSync = false) },
        Spec(store.stock, com.derekflores.contractorofficepro.model.StockItem.serializer()) { r, _ -> r.copy(needsSync = false) },
        Spec(store.tools, com.derekflores.contractorofficepro.model.Tool.serializer()) { r, old -> r.copy(needsSync = false, photoFileName = old?.photoFileName) },
        Spec(store.media, com.derekflores.contractorofficepro.model.Media.serializer()) { r, old ->
            r.copy(needsSync = false, localFileName = old?.localFileName)
        },
    )

    val status = MutableStateFlow(Status.IDLE)
    val pendingCount = MutableStateFlow(0)
    private val lock = Mutex()
    private var current = ""
    private var debounce: Job? = null

    fun syncSoon(afterMillis: Long = 3_000) {
        refreshPending()
        debounce?.cancel()
        debounce = scope.launch {
            delay(afterMillis)
            syncNow()
        }
    }

    suspend fun syncNow() = lock.withLock {
        status.value = Status.SYNCING
        try {
            for (spec in specs) if (spec.push) { current = "push ${spec.table.name}"; push(spec) }
            for (spec in specs) { current = "pull ${spec.table.name}"; pull(spec) }
            status.value = Status.IDLE
        } catch (e: Exception) {
            // Table/column-level reason only (no row contents), for diagnosing sync problems in logcat.
            android.util.Log.w("COPSync", "sync failed at ${current}: ${e::class.simpleName}: ${e.message?.take(300)}")
            status.value = if (e is java.io.IOException || e.cause is java.io.IOException ||
                e::class.simpleName?.contains("HttpRequest") == true) Status.OFFLINE else Status.FAILED
        }
        refreshPending()
    }

    private suspend fun <T : Record> push(spec: Spec<T>) {
        val dirty = spec.table.all.filter { it.needsSync && it.orgId == orgId }
        if (dirty.isEmpty()) return
        val snapshot = dirty.map { it to toRow(spec.serializer, it) }
        if (spec.updateOnly) {
            for ((record, row) in snapshot) {
                transport.update(JsonObject(row - setOf("id", "org_id", "created_at", "user_id", "role")), record.id, spec.table.name)
            }
        } else {
            snapshot.chunked(500).forEach { chunk -> transport.upsert(chunk.map { JsonObject(it.second) }, spec.table.name) }
        }
        // Rows edited again mid-push stay dirty.
        for ((record, _) in snapshot) {
            spec.table.update(record.id) { current ->
                if (current.updatedAt == record.updatedAt) spec.clean(current, current) else current
            }
        }
    }

    private suspend fun <T : Record> pull(spec: Spec<T>) {
        val key = "sync.$orgId.cursor.${spec.table.name}"
        val cursor = cursors[key]?.let { runCatching { InstantSerializer.parse(it) }.getOrNull() }
        val since = cursor?.minusSeconds(5) ?: Instant.EPOCH
        var newest = cursor
        var offset = 0
        while (true) {
            val rows = transport.changes(spec.table.name, orgId, since, offset, 500)
            val incoming = mutableListOf<T>()
            for (row in rows) {
                val record = runCatching { AppJson.decodeFromJsonElement(spec.serializer, row) }.getOrNull() ?: continue
                row["server_updated_at"]?.jsonPrimitive?.content?.let { runCatching { InstantSerializer.parse(it) }.getOrNull() }
                    ?.let { if (newest == null || it > newest) newest = it }
                val existing = spec.table[record.id]
                // Keep a local unsynced edit only if it's newer than the server's copy (1 ms tolerance).
                if (existing == null || !existing.needsSync || !record.updatedAt.isBefore(existing.updatedAt.minusMillis(1))) {
                    incoming += spec.clean(record, existing)
                }
            }
            spec.table.putAll(incoming)
            if (rows.size < 500) break
            offset += 500
        }
        newest?.let { if (cursor == null || it > cursor) cursors[key] = InstantSerializer.format(it) }
    }

    internal fun <T : Record> toRow(serializer: KSerializer<T>, record: T): Map<String, kotlinx.serialization.json.JsonElement> =
        AppJson.encodeToJsonElement(serializer, record).jsonObject - setOf("needs_sync", "local_file_name", "photo_file_name", "server_updated_at")

    private fun refreshPending() {
        pendingCount.value = specs.filter { it.push }.sumOf { spec -> spec.table.all.count { it.needsSync && it.orgId == orgId } }
    }
}
