package com.derekflores.contractorofficepro.data

import com.derekflores.contractorofficepro.model.Record
import com.derekflores.contractorofficepro.util.AppJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/**
 * One table on disk: a JSON file, loaded once, observed as a StateFlow, written atomically after each change.
 * Small and dependency-free; a contractor's data (hundreds of jobs) fits easily. Offline-first: every edit lands
 * here first and the sync engine pushes it later.
 */
class Table<T : Record>(
    val name: String,
    private val serializer: KSerializer<T>,
    private val directory: File,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val file = File(directory, "$name.json")
    private val writeLock = Mutex()
    private val _rows = MutableStateFlow(load())
    val rows: StateFlow<Map<String, T>> = _rows.asStateFlow()

    val all: List<T> get() = _rows.value.values.toList()
    val live: List<T> get() = all.filter { it.deletedAt == null }
    operator fun get(id: String?): T? = id?.let { _rows.value[it] }

    fun put(record: T) = putAll(listOf(record))

    fun putAll(records: List<T>) {
        if (records.isEmpty()) return
        _rows.update { current -> current + records.associateBy { it.id } }
        persist()
    }

    fun update(id: String, change: (T) -> T): T? {
        var result: T? = null
        _rows.update { current ->
            val existing = current[id] ?: return@update current
            val changed = change(existing)
            result = changed
            current + (id to changed)
        }
        persist()
        return result
    }

    private fun load(): Map<String, T> = runCatching {
        if (!file.exists()) emptyMap()
        else AppJson.decodeFromString(ListSerializer(serializer), file.readText()).associateBy { it.id }
    }.getOrElse { emptyMap() }

    private fun persist() {
        val snapshot = _rows.value.values.toList()
        scope.launch {
            writeLock.withLock {
                directory.mkdirs()
                val tmp = File(directory, "$name.json.tmp")
                tmp.writeText(AppJson.encodeToString(ListSerializer(serializer), snapshot))
                tmp.renameTo(file)
            }
        }
    }

    /** Waits for pending writes (tests, and before the app goes to the background). */
    suspend fun flush() = writeLock.withLock { }
}

/** All tables for one install. */
class LocalStore(directory: File, scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)) {
    val organizations = Table("organizations", com.derekflores.contractorofficepro.model.Organization.serializer(), directory, scope)
    val members = Table("members", com.derekflores.contractorofficepro.model.Member.serializer(), directory, scope)
    val clients = Table("clients", com.derekflores.contractorofficepro.model.Client.serializer(), directory, scope)
    val jobs = Table("jobs", com.derekflores.contractorofficepro.model.Job.serializer(), directory, scope)
    val estimates = Table("estimates", com.derekflores.contractorofficepro.model.Estimate.serializer(), directory, scope)
    val lineItems = Table("line_items", com.derekflores.contractorofficepro.model.LineItem.serializer(), directory, scope)
    val media = Table("media", com.derekflores.contractorofficepro.model.Media.serializer(), directory, scope)
    val priceBook = Table("price_book_items", com.derekflores.contractorofficepro.model.PriceBookItem.serializer(), directory, scope)
    val materials = Table("material_items", com.derekflores.contractorofficepro.model.MaterialItem.serializer(), directory, scope)
    val stock = Table("stock_items", com.derekflores.contractorofficepro.model.StockItem.serializer(), directory, scope)
    val tools = Table("tools", com.derekflores.contractorofficepro.model.Tool.serializer(), directory, scope)
}
