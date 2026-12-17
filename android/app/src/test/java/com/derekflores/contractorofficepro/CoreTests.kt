package com.derekflores.contractorofficepro

import com.derekflores.contractorofficepro.api.Interpretation
import com.derekflores.contractorofficepro.api.PriceResponse
import com.derekflores.contractorofficepro.api.PricedLine
import com.derekflores.contractorofficepro.api.WorkTask
import com.derekflores.contractorofficepro.data.EstimateDraft
import com.derekflores.contractorofficepro.data.LineDraft
import com.derekflores.contractorofficepro.data.LocalStore
import com.derekflores.contractorofficepro.data.Repository
import com.derekflores.contractorofficepro.domain.Calculator
import com.derekflores.contractorofficepro.domain.NoteComposer
import com.derekflores.contractorofficepro.domain.OpenQuestion
import com.derekflores.contractorofficepro.domain.Readiness
import com.derekflores.contractorofficepro.domain.Trade
import com.derekflores.contractorofficepro.domain.unitLabel
import com.derekflores.contractorofficepro.media.PhotoStore
import com.derekflores.contractorofficepro.model.AppLanguage
import com.derekflores.contractorofficepro.model.LineItem
import com.derekflores.contractorofficepro.model.Media
import com.derekflores.contractorofficepro.model.Organization
import com.derekflores.contractorofficepro.sync.CursorStore
import com.derekflores.contractorofficepro.sync.SyncEngine
import com.derekflores.contractorofficepro.sync.SyncTransport
import com.derekflores.contractorofficepro.util.AppJson
import com.derekflores.contractorofficepro.util.InstantSerializer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal
import java.nio.file.Files
import java.time.Instant

class CalculatorTests {
    private fun line(qty: String, price: String, taxable: Boolean = true) =
        LineItem(orgId = "o", estimateId = "e", qty = BigDecimal(qty), unitPrice = BigDecimal(price), taxable = taxable)

    @Test fun linesRoundToCentsThenTaxOnTaxableOnly() {
        val t = Calculator.totals(listOf(line("3", "3.335"), line("1", "185", taxable = false)), BigDecimal("0.0725"))
        assertEquals(BigDecimal("10.01"), Calculator.lineTotal(BigDecimal("3"), BigDecimal("3.335")))
        assertEquals(BigDecimal("195.01"), t.subtotal)
        assertEquals(BigDecimal("0.73"), t.tax) // 10.01 × 7.25 % = 0.7257 → 0.73
        assertEquals(BigDecimal("195.74"), t.total)
    }

    @Test fun deletedLinesDoNotCount() {
        val deleted = line("1", "100").copy(deletedAt = Instant.now())
        assertEquals(BigDecimal("0.00"), Calculator.totals(listOf(deleted), BigDecimal.ZERO).total)
    }
}

class DomainTests {
    @Test fun questionsDecodeJsonAndLegacyLinesLikeTheIPhone() {
        assertEquals(listOf("Where?", "How far?"), OpenQuestion.decode("Where?\nHow far?").map { it.question })
        val stored = OpenQuestion.encode(listOf(OpenQuestion("Panel inside?", listOf("Yes", "No")), OpenQuestion(" ")))
        assertEquals("""[{"question":"Panel inside?","choices":["Yes","No"]}]""", stored)
        assertEquals(listOf(OpenQuestion("Panel inside?", listOf("Yes", "No"))), OpenQuestion.decode(stored))
        assertNull(OpenQuestion.encode(emptyList()))
    }

    @Test fun noteComposerAppendsWithoutOverwriting() {
        assertEquals("Panel upgrade", NoteComposer.append("Panel upgrade", ""))
        assertEquals("Panel upgrade, EV charger", NoteComposer.append("EV charger", "Panel upgrade"))
        assertEquals("Panel upgrade, EV charger", NoteComposer.append("EV charger", "Panel upgrade,"))
        assertEquals("Cambiar panel. cargador", NoteComposer.append("cargador", "Cambiar panel."))
        assertEquals("Notes  ", NoteComposer.append("   ", "Notes  "))
    }

    @Test fun readinessBlocksMissingPricesButNotBallparks() {
        val ballpark = LineItem(orgId = "o", estimateId = "e", priceSource = "ai_estimate", unitPrice = BigDecimal(385))
        val missing = LineItem(orgId = "o", estimateId = "e", priceSource = "none")
        assertEquals(Readiness.Ready, Readiness.check(listOf(ballpark)))
        assertEquals(1, Readiness.unconfirmedAiPrices(listOf(ballpark)))
        assertEquals(Readiness.Missing(1, 0), Readiness.check(listOf(ballpark, missing)))
        assertEquals(Readiness.Empty, Readiness.check(emptyList()))
    }

    @Test fun spanishUnitsOnCustomerPdf() {
        assertEquals("pza", unitLabel("each", AppLanguage.ES))
        assertEquals("pies lin.", unitLabel("linear ft", AppLanguage.ES))
        assertEquals("each", unitLabel("each", AppLanguage.EN))
    }
}

class RowMappingTests {
    @Test fun recordsSerializeToTheSupabaseColumnNames() {
        val org = Organization(id = "o1", name = "Flores", taxRate = BigDecimal("0.0725"), defaultLanguage = "es")
        val row = AppJson.encodeToJsonElement(Organization.serializer(), org).jsonObject
        assertEquals("0.0725", row["tax_rate"]!!.jsonPrimitive.content)
        assertTrue(row.containsKey("default_language") && row.containsKey("cslb_license") && row.containsKey("org_id"))

        val line = LineItem(orgId = "o1", estimateId = "e1", descriptionEs = "Panel", priceSource = "ai_estimate")
        val lrow = AppJson.encodeToJsonElement(LineItem.serializer(), line).jsonObject
        for (column in listOf("estimate_id", "description_en", "description_es", "unit_price", "price_source", "task_code", "updated_at")) {
            assertTrue("missing $column", lrow.containsKey(column))
        }
    }

    @Test fun serverRowsDecodeWithExtraColumnsAndMicroseconds() {
        val json = """{"id":"l1","org_id":"o1","estimate_id":"e1","position":2,"description_en":"Panel","description_es":"",
            "qty":1,"unit":"job","unit_price":2100.00,"taxable":true,"source":"ai","task_code":"ELEC.PANEL.UPGRADE",
            "price_source":"reference","price_note":null,"preliminary":true,"price_book_item_id":null,
            "created_at":"2026-11-25T13:00:00.123456+00:00","updated_at":"2026-11-25T13:00:00.123+00:00",
            "server_updated_at":"2026-11-25T13:00:01.5+00:00","deleted_at":null}"""
        val line = AppJson.decodeFromString(LineItem.serializer(), json)
        assertEquals(0, BigDecimal("2100").compareTo(line.unitPrice))
        assertEquals(Instant.parse("2026-11-25T13:00:00.123Z"), line.updatedAt)
        assertTrue(line.needsSync) // default; the sync engine marks pulled rows clean
    }

    @Test fun timestampsKeepMillisecondsExactly() {
        val t = Instant.parse("2026-11-25T13:00:00.1235Z")
        assertEquals("2026-11-25T13:00:00.124Z", InstantSerializer.format(t))
        assertEquals(Instant.parse("2026-11-25T13:00:00.124Z"), InstantSerializer.parse(InstantSerializer.format(t)))
    }
}

/** In-memory server with the same last-write-wins guard as the real trigger. */
class FakeTransport : SyncTransport {
    val tables = mutableMapOf<String, MutableMap<String, JsonObject>>()
    var clock = Instant.parse("2026-11-25T12:00:00Z")
    override suspend fun upsert(rows: List<JsonObject>, table: String) = rows.forEach { write(it, table) }
    override suspend fun update(row: JsonObject, id: String, table: String) {
        val existing = tables[table]?.get(id) ?: return
        write(JsonObject(existing + row), table)
    }
    override suspend fun changes(table: String, orgId: String, since: Instant, offset: Int, limit: Int) =
        tables[table].orEmpty().values.filter { it["org_id"]?.jsonPrimitive?.content == orgId &&
            InstantSerializer.parse(it["server_updated_at"]!!.jsonPrimitive.content) > since }
            .sortedBy { it["server_updated_at"]!!.jsonPrimitive.content }.drop(offset).take(limit)

    private fun write(row: JsonObject, table: String) {
        val id = row["id"]!!.jsonPrimitive.content
        val old = tables[table]?.get(id)
        val newStamp = row["updated_at"]?.jsonPrimitive?.content?.let(InstantSerializer::parse)
        val oldStamp = old?.get("updated_at")?.jsonPrimitive?.content?.let(InstantSerializer::parse)
        if (newStamp != null && oldStamp != null && newStamp < oldStamp) return
        clock = clock.plusMillis(1)
        tables.getOrPut(table) { mutableMapOf() }[id] =
            JsonObject((old ?: emptyMap()) + row + ("server_updated_at" to JsonPrimitive(InstantSerializer.format(clock))))
    }
}

class MapCursors : CursorStore {
    val map = mutableMapOf<String, String>()
    override fun get(key: String) = map[key]
    override fun set(key: String, value: String) { map[key] = value }
}

class SyncAndRepositoryTests {
    private fun tempDir(): File = Files.createTempDirectory("cop").toFile()
    private val orgId = "11111111-1111-1111-1111-111111111111"

    private fun phone(server: FakeTransport): Triple<LocalStore, Repository, SyncEngine> {
        val dir = tempDir()
        val store = LocalStore(File(dir, "db"))
        store.organizations.put(Organization(id = orgId, name = "Flores", taxRate = BigDecimal("0.10"), needsSync = false))
        val sync = SyncEngine(store, server, orgId, MapCursors(), CoroutineScope(Dispatchers.Unconfined))
        val repo = Repository(orgId, "m1", store, PhotoStore(File(dir, "media"))) {}
        return Triple(store, repo, sync)
    }

    private fun draft() = EstimateDraft(
        Interpretation(tasks = listOf(WorkTask(descriptionEn = "Panel")), excludedWork = listOf("Subpanel"),
                       questions = listOf(OpenQuestion("Charger bought?", listOf("Yes", "No")))),
        PriceResponse(listOf(
            PricedLine(taskCode = "ELEC.PANEL.UPGRADE", descriptionEn = "Panel 200A", quantity = BigDecimal.ONE, unit = "job",
                       unitPrice = BigDecimal("2100.00"), priceSource = "reference", sourceName = "Pilot LA", appliesTo = "200A panel"),
            PricedLine(taskCode = "ELEC.CIRCUIT.NEW", descriptionEn = "New 40A circuit", quantity = BigDecimal.ONE, unit = "each",
                       unitPrice = BigDecimal("385"), priceSource = "ai_estimate", sourceName = "AI ballpark",
                       note = "AI ballpark: ~6 h. Check this price before sending."))))

    @Test fun quickEstimateCreatesClientJobEstimateWithTotals() {
        val (store, repo, _) = phone(FakeTransport())
        val e = repo.createQuickEstimate(Trade.ELECTRICAL, "Electrical", null, " Ana López ", "323", "panel", AppLanguage.ES, emptyList(), draft())
        val job = store.jobs[e.jobId]!!
        assertEquals("Electrical · Ana López", job.title)
        assertEquals("Ana López", store.clients[job.clientId]!!.name)
        assertEquals(BigDecimal("2485.00"), e.subtotal)
        assertEquals(BigDecimal("2733.50"), e.total) // 10 % tax
        val ballpark = repo.lines(e.id).first { it.isAiBallpark }
        assertEquals("AI ballpark: ~6 h. Check this price before sending.", ballpark.priceNote) // source name not repeated
        assertEquals(listOf(OpenQuestion("Charger bought?", listOf("Yes", "No"))), OpenQuestion.decode(e.openQuestions))
    }

    @Test fun confirmingOrSavingABallparkMarksItChecked() {
        val (_, repo, _) = phone(FakeTransport())
        val e = repo.createQuickEstimate(Trade.ELECTRICAL, "Electrical", null, null, null, "x", AppLanguage.EN, emptyList(), draft())
        val line = repo.lines(e.id).first { it.isAiBallpark }
        repo.saveLine(LineDraft.of(line), line.id, e.id)
        val saved = repo.lines(e.id).first { it.id == line.id }
        assertEquals("manual", saved.priceSource)
        assertFalse(saved.preliminary)
    }

    @Test fun twoPhonesSyncAndLastWriteWins() = runBlocking {
        val server = FakeTransport()
        val (store1, repo1, sync1) = phone(server)
        val e = repo1.createQuickEstimate(Trade.ELECTRICAL, "Electrical", null, "Ana", null, "x", AppLanguage.EN, emptyList(), draft())
        store1.media.put(Media(orgId = orgId, jobId = e.jobId, localFileName = "only-on-phone-1.jpg"))
        sync1.syncNow()
        assertEquals(SyncEngine.Status.IDLE, sync1.status.value)
        assertEquals(0, sync1.pendingCount.value)
        val pushedMedia = server.tables["media"]!!.values.first()
        assertFalse("device-only fields never upload", pushedMedia.containsKey("local_file_name") || pushedMedia.containsKey("needs_sync"))
        assertEquals("ai_estimate", server.tables["line_items"]!!.values.first { it["description_en"]!!.jsonPrimitive.content == "New 40A circuit" }["price_source"]!!.jsonPrimitive.content)

        val (store2, _, sync2) = phone(server)
        sync2.syncNow()
        assertEquals(2, store2.lineItems.live.size)
        assertEquals("Ana", store2.clients.live.single().name)
        assertNull(store2.media.live.single().localFileName)

        // Phone 2 edits later; phone 1's older offline edit loses.
        val client1 = store1.clients.live.single()
        store1.clients.put(client1.copy(phone = "111", updatedAt = client1.updatedAt.plusMillis(10), needsSync = true))
        val client2 = store2.clients.live.single()
        store2.clients.put(client2.copy(phone = "222", updatedAt = client2.updatedAt.plusMillis(500), needsSync = true))
        sync2.syncNow()
        sync1.syncNow()
        assertEquals("222", store1.clients.live.single().phone)
    }

    @Test fun localStoreSurvivesARestart() = runBlocking {
        val dir = tempDir()
        val store = LocalStore(dir)
        store.organizations.put(Organization(id = orgId, name = "Flores"))
        store.organizations.flush()
        Thread.sleep(200)
        store.organizations.flush()
        assertEquals("Flores", LocalStore(dir).organizations[orgId]?.name)
    }
}
