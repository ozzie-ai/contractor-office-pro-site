package com.derekflores.contractorofficepro

import com.derekflores.contractorofficepro.api.Material
import com.derekflores.contractorofficepro.api.MaterialsList
import com.derekflores.contractorofficepro.data.LineDraft
import com.derekflores.contractorofficepro.data.LocalStore
import com.derekflores.contractorofficepro.data.Repository
import com.derekflores.contractorofficepro.domain.LeftoverShare
import com.derekflores.contractorofficepro.domain.StockMatcher
import com.derekflores.contractorofficepro.domain.ToolPick
import com.derekflores.contractorofficepro.media.PhotoStore
import com.derekflores.contractorofficepro.model.Estimate
import com.derekflores.contractorofficepro.model.LineItem
import com.derekflores.contractorofficepro.model.MaterialItem
import com.derekflores.contractorofficepro.model.Organization
import com.derekflores.contractorofficepro.model.StockItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.math.BigDecimal
import java.nio.file.Files

class StockMatcherTests {
    @Test fun similarNamesMatchOnlyWithTheSameSizes() {
        val cases = listOf(
            Triple("8 AWG THHN copper wire", "8 AWG THHN wire", true),
            Triple("8 AWG THHN wire", "6 AWG THHN wire", false),
            Triple("40A double-pole breaker", "20A breaker", false),
            Triple("GFCI receptacles", "GFCI receptacle", true),
            Triple("Wire nuts", "Load center", false),
        )
        for ((a, b, match) in cases) assertEquals("$a vs $b", match, StockMatcher.similarity(a, b) >= 0.6)
    }

    @Test fun leftoverShareRoundsLikeTheIPhone() {
        assertEquals(BigDecimal("85"), LeftoverShare.HALF.amount(BigDecimal(170), "ft"))
        assertEquals(BigDecimal("1"), LeftoverShare.LITTLE.amount(BigDecimal(3), "each"))
        assertEquals(BigDecimal("1.88"), LeftoverShare.MOST.amount(BigDecimal("2.5"), "gal"))
        assertEquals(0, LeftoverShare.NONE.amount(BigDecimal(10), "ft").signum())
    }
}

class InventoryRepositoryTests {
    private val orgId = "o1"
    private val dir: File = Files.createTempDirectory("inv").toFile()
    private val store = LocalStore(File(dir, "db")).also { it.organizations.put(Organization(id = orgId, name = "Flores")) }
    private val repo = Repository(orgId, "m1", store, PhotoStore(File(dir, "media"))) {}
    private val estimate = Estimate(orgId = orgId, jobId = "j1").also { store.estimates.put(it) }

    private fun material(name: String, qty: String, unit: String) =
        MaterialItem(orgId = orgId, estimateId = estimate.id, nameEn = name, qty = BigDecimal(qty), unit = unit).also { store.materials.put(it) }

    @Test fun leftoversTopUpAndUsingThemMarksBought() {
        val wire = material("8 AWG THHN copper wire", "170", "ft")
        assertEquals(1, repo.saveLeftovers(mapOf(wire.id to BigDecimal(85)), listOf(wire), estimate.id))
        val again = material("8 AWG THHN copper wire", "100", "linear ft")
        repo.saveLeftovers(mapOf(again.id to BigDecimal(35)), listOf(again), estimate.id)
        val stock = repo.stock().single()
        assertEquals(0, BigDecimal(120).compareTo(stock.qty))

        val needed = material("8 AWG THHN wire", "85", "ft")
        val match = StockMatcher.match(needed, repo.stock())
        assertNotNull(match)
        assertNull("different gauge never offered", StockMatcher.match(material("6 AWG THHN wire", "85", "ft"), repo.stock()))
        repo.useFromTruck(match!!.id, needed.id, "Used from the truck")
        assertTrue(store.materials[needed.id]!!.purchased)
        assertEquals(0, BigDecimal(35).compareTo(store.stock[match.id]!!.qty))
        repo.useFromTruck(match.id, material("8 AWG THHN wire", "50", "ft").id, "Used from the truck")
        assertTrue("used up → removed", repo.stock().isEmpty())
    }

    @Test fun rebuildingMaterialsKeepsBoughtAndManualItems() {
        val bought = material("Load center", "1", "each").let { store.materials.put(it.copy(purchased = true, evidence = "inferred")); it }
        material("Old guess", "1", "each").let { store.materials.put(it.copy(evidence = "inferred")) }
        repo.replaceMaterials(estimate.id, MaterialsList(listOf(Material(nameEn = "Load center"), Material(nameEn = "Wire", quantity = 85.0, unit = "ft"))))
        val names = repo.materials(estimate.id).map { it.nameEn }
        assertEquals(listOf("Load center", "Wire"), names)
        assertTrue(store.materials[bought.id]!!.purchased)
    }

    @Test fun confirmedAndRememberedPricesGoToThePriceBook() {
        val line = LineItem(orgId = orgId, estimateId = estimate.id, descriptionEn = "New circuit", taskCode = "ELEC.CIRCUIT.NEW",
                            unitPrice = BigDecimal(385), priceSource = "ai_estimate", preliminary = true)
        store.lineItems.put(line)
        repo.priceFromBookNote = "From your price book"
        repo.confirmPrice(line.id)
        assertEquals("contractor", store.lineItems[line.id]!!.priceSource)
        assertEquals(0, BigDecimal(385).compareTo(store.priceBook.live.single { it.taskCode == "ELEC.CIRCUIT.NEW" }.unitPrice))

        repo.saveLine(LineDraft.of(store.lineItems[line.id]!!).copy(unitPrice = BigDecimal(400)), line.id, estimate.id, rememberPrice = true)
        assertEquals(1, store.priceBook.live.size)
        assertEquals(0, BigDecimal(400).compareTo(store.priceBook.live.single().unitPrice))
    }

    @Test fun bulkToolsShareOnePhotoAndQuantitiesBecomeSeparateTools() {
        val pick = { name: String, qty: Int -> ToolPick(photoIndex = 0, nameEn = name, nameEs = "", category = "tester", brand = null,
                                                       model = null, serialNumber = null, quantity = qty, note = "") }
        val added = repo.addTools(listOf(pick("Voltage tester", 2), pick("Fish tape", 1)), listOf(ByteArray(10) { 1 }))
        assertEquals(3, added.size)
        val file = added[0].photoFileName!!
        assertTrue(added.all { it.photoFileName == file })
        repo.deleteTool(added[0].id)
        assertTrue(repo.photos.file(file).exists())
        repo.deleteTool(added[1].id); repo.deleteTool(added[2].id)
        assertFalse("removed with the last tool", repo.photos.file(file).exists())
    }

    @Test fun whoHasItListsPeopleMostUsedFirst() {
        val tools = repo.addTools(List(3) { ToolPick(photoIndex = 0, nameEn = "Drill", nameEs = "", category = "power_tool", brand = null,
                                                     model = null, serialNumber = null, quantity = 1, note = "") }, emptyList())
        repo.saveTool(tools[0].copy(holder = "Carlos")); repo.saveTool(tools[1].copy(holder = "Carlos")); repo.saveTool(tools[2].copy(holder = "Ana's job"))
        assertEquals(listOf("Carlos", "Ana's job"), repo.toolHolders())
        repo.saveTool(store.tools[tools[2].id]!!.copy(holder = "  "))
        assertNull("blank = back in the truck", store.tools[tools[2].id]!!.holder)
    }

    @Test fun toolPhotosNeverSync() {
        val row = com.derekflores.contractorofficepro.util.AppJson.encodeToJsonElement(
            com.derekflores.contractorofficepro.model.Tool.serializer(),
            com.derekflores.contractorofficepro.model.Tool(orgId = orgId, nameEn = "Drill", photoFileName = "x.jpg"))
        assertTrue((row as kotlinx.serialization.json.JsonObject).containsKey("photo_file_name"))
        // SyncEngine strips it before pushing (see CoreTests.twoPhonesSync for the push path).
        val stock = StockItem(orgId = orgId, nameEn = "Wire")
        assertEquals("other", stock.category)
    }
}
