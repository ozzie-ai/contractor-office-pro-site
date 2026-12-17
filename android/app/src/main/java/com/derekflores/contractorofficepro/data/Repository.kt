package com.derekflores.contractorofficepro.data

import com.derekflores.contractorofficepro.api.PricedLine
import com.derekflores.contractorofficepro.domain.Calculator
import com.derekflores.contractorofficepro.domain.OpenQuestion
import com.derekflores.contractorofficepro.domain.Trade
import com.derekflores.contractorofficepro.media.PhotoStore
import com.derekflores.contractorofficepro.model.AppLanguage
import com.derekflores.contractorofficepro.model.Client
import com.derekflores.contractorofficepro.model.Estimate
import com.derekflores.contractorofficepro.model.Job
import com.derekflores.contractorofficepro.model.LineItem
import com.derekflores.contractorofficepro.model.Media
import com.derekflores.contractorofficepro.model.MaterialItem
import com.derekflores.contractorofficepro.model.Organization
import com.derekflores.contractorofficepro.model.PriceBookItem
import com.derekflores.contractorofficepro.model.StockItem
import com.derekflores.contractorofficepro.model.Tool
import com.derekflores.contractorofficepro.api.MaterialsList
import com.derekflores.contractorofficepro.domain.StockMatcher
import com.derekflores.contractorofficepro.domain.ToolPick
import com.derekflores.contractorofficepro.util.nilIfBlank
import com.derekflores.contractorofficepro.util.now
import java.math.BigDecimal

/** What the AI drafted and the server priced. Nothing is saved until the contractor creates the estimate. */
data class EstimateDraft(val interpretation: com.derekflores.contractorofficepro.api.Interpretation,
                         val pricing: com.derekflores.contractorofficepro.api.PriceResponse)

/** What the contractor's answers would change, priced and ready for review. */
data class RefinementProposal(
    val answers: List<com.derekflores.contractorofficepro.api.QuestionAnswer>,
    val adds: List<PricedLine>,
    val updates: List<com.derekflores.contractorofficepro.api.LineUpdate>,
    val exclusions: List<String>,
    val remainingQuestions: List<OpenQuestion>,
) {
    val isEmpty get() = adds.isEmpty() && updates.isEmpty() && exclusions.isEmpty()
}

/** Editing a line: a value copy, so Cancel discards. */
data class LineDraft(
    val descriptionEn: String = "",
    val descriptionEs: String = "",
    val qty: BigDecimal = BigDecimal.ONE,
    val unit: String = "ea",
    val unitPrice: BigDecimal = BigDecimal.ZERO,
) {
    val isValid get() = descriptionEn.isNotBlank() && qty.signum() >= 0 && unitPrice.signum() >= 0

    companion object {
        fun of(line: LineItem) = LineDraft(line.descriptionEn, line.descriptionEs, line.qty, line.unit, line.unitPrice)
    }
}

/**
 * The signed-in business: every local write goes through here so it is stamped, saved and synced the same way
 * (the Android twin of the iPhone app's Workspace).
 */
class Repository(
    val orgId: String,
    val memberId: String,
    val store: LocalStore,
    val photos: PhotoStore,
    private val onChange: () -> Unit,
) {
    val organization: Organization? get() = store.organizations[orgId]
    val taxRate: BigDecimal get() = organization?.taxRate ?: BigDecimal.ZERO

    fun lines(estimateId: String) = store.lineItems.live.filter { it.estimateId == estimateId }.sortedBy { it.position }
    fun photos(jobId: String) = store.media.live.filter { it.jobId == jobId && it.kind == "photo" }.sortedBy { it.capturedAt }

    // MARK: Estimates

    /** `customerLanguage`: the language the customer gets documents in (a new client is saved with it). */
    fun createQuickEstimate(trade: Trade, tradeTitle: String, client: Client?, newClientName: String?, newClientPhone: String?,
                            notes: String, customerLanguage: AppLanguage, photos: List<ByteArray>, draft: EstimateDraft): Estimate {
        var chosen = client
        if (chosen == null && newClientName.nilIfBlank() != null) {
            chosen = Client(orgId = orgId, name = newClientName!!.trim(), phone = newClientPhone.nilIfBlank(),
                            preferredLanguage = customerLanguage.code)
            store.clients.put(chosen)
        }
        val job = Job(orgId = orgId, clientId = chosen?.id, title = chosen?.let { "$tradeTitle · ${it.name}" } ?: tradeTitle,
                      address = chosen?.address, status = "estimating", assignedTo = memberId)
        store.jobs.put(job)
        photos.forEach { addPhoto(it, job.id) }
        return createEstimate(job, notes, AppLanguage.of(chosen?.preferredLanguage ?: customerLanguage.code), draft)
    }

    /** The customer's language for a job: its client's preference, else the business default. */
    fun customerLanguage(job: Job?): AppLanguage =
        AppLanguage.of(job?.clientId?.let { store.clients[it]?.preferredLanguage } ?: organization?.defaultLanguage)

    /** `customerLanguage`: the language the estimate is prepared and sent in (the customer's, not the notes'). */
    fun createEstimate(job: Job, notes: String, customerLanguage: AppLanguage, draft: EstimateDraft): Estimate {
        val i = draft.interpretation
        var estimate = Estimate(orgId = orgId, jobId = job.id, language = customerLanguage.code, internalNotes = notes.nilIfBlank(),
                                exclusions = (i.excludedWork + i.futureWork).joinToString("\n").nilIfBlank(),
                                openQuestions = OpenQuestion.encode(i.openQuestions))
        val lines = draft.pricing.lines.mapIndexed { index, priced -> makeLine(priced, estimate.id, index) }
        store.lineItems.putAll(lines)
        estimate = withTotals(estimate, lines)
        store.estimates.put(estimate)
        if (job.status == "lead") store.jobs.update(job.id) { it.copy(status = "estimating", updatedAt = now(), needsSync = true) }
        onChange()
        return estimate
    }

    private fun makeLine(priced: PricedLine, estimateId: String, position: Int): LineItem {
        // The AI ballpark note already starts with its source name; don't repeat it.
        val source = if (priced.note != null && priced.sourceName != null && priced.note.startsWith(priced.sourceName)) null
                     else priced.sourceName
        return LineItem(orgId = orgId, estimateId = estimateId, position = position, descriptionEn = priced.descriptionEn,
                        descriptionEs = priced.descriptionEs, qty = priced.quantity ?: BigDecimal.ZERO,
                        unit = priced.unit ?: "ea", unitPrice = priced.unitPrice ?: BigDecimal.ZERO, source = "ai",
                        taskCode = priced.taskCode,
                        priceSource = priced.priceSource.takeIf { it in setOf("contractor", "reference", "ai_estimate", "manual") } ?: "none",
                        preliminary = priced.preliminary,
                        priceNote = listOfNotNull(priced.breakdown?.let(formatBreakdown), source, priced.appliesTo, priced.note).mapNotNull { it.nilIfBlank() }
                            .joinToString(" · ").nilIfBlank())
    }

    /** Saves a line (new when `lineId` is null). Saving an AI ballpark line, changed or not, means it was checked. */
    fun saveLine(draft: LineDraft, lineId: String?, estimateId: String, rememberPrice: Boolean = false) {
        val existing = store.lineItems[lineId]
        val base = existing ?: LineItem(orgId = orgId, estimateId = estimateId,
                                        position = (lines(estimateId).maxOfOrNull { it.position } ?: -1) + 1)
        val priceChanged = existing == null || existing.unitPrice.compareTo(draft.unitPrice) != 0 || existing.isAiBallpark
        var line = base.copy(descriptionEn = draft.descriptionEn.trim(), descriptionEs = draft.descriptionEs.trim(),
                             qty = draft.qty, unit = draft.unit.trim().ifEmpty { "ea" }, updatedAt = now(), needsSync = true)
        if (priceChanged) {
            line = line.copy(unitPrice = draft.unitPrice, priceSource = if (draft.unitPrice.signum() > 0) "manual" else "none",
                             preliminary = false, priceNote = null)
        }
        if (rememberPrice && line.taskCode != null && line.unitPrice.signum() > 0) {
            rememberInBook(line)
            line = line.copy(priceSource = "contractor", preliminary = false, priceNote = priceFromBookNote)
        }
        store.lineItems.put(line)
        recalculate(estimateId)
    }

    /** Set by the UI: the localized "How the AI figured it" sentence for an AI ballpark line. */
    var formatBreakdown: (com.derekflores.contractorofficepro.api.PriceBreakdown) -> String = { b ->
        "Labor ${b.laborHours.stripTrailingZeros().toPlainString()} h x ${b.laborRate.stripTrailingZeros().toPlainString()}/h"
    }

    /** Set by the UI to the localized "From your price book" note. */
    var priceFromBookNote: String? = null

    /** One tap "this price looks right" on an AI ballpark line; remembered in the price book when it has a task code. */
    fun confirmPrice(lineId: String) {
        val current = store.lineItems[lineId] ?: return
        val line = if (current.taskCode != null) {
            rememberInBook(current)
            current.copy(priceSource = "contractor", preliminary = false, priceNote = priceFromBookNote, updatedAt = now(), needsSync = true)
        } else {
            current.copy(priceSource = "manual", preliminary = false, priceNote = null, updatedAt = now(), needsSync = true)
        }
        store.lineItems.put(line)
        recalculate(line.estimateId)
    }

    private fun rememberInBook(line: LineItem) {
        val existing = store.priceBook.live.firstOrNull { it.orgId == orgId && it.taskCode == line.taskCode }
        store.priceBook.put((existing ?: PriceBookItem(orgId = orgId, nameEn = line.descriptionEn, unit = line.unit))
            .copy(taskCode = line.taskCode, unitPrice = line.unitPrice, unit = line.unit, updatedAt = now(), needsSync = true))
    }

    fun createBlankEstimate(jobId: String): Estimate {
        val estimate = Estimate(orgId = orgId, jobId = jobId, language = organization?.defaultLanguage ?: "en")
        store.estimates.put(estimate)
        onChange()
        return estimate
    }

    fun deleteLine(lineId: String) {
        val line = store.lineItems.update(lineId) { it.copy(deletedAt = now(), updatedAt = now(), needsSync = true) } ?: return
        recalculate(line.estimateId)
    }

    fun deleteEstimate(estimateId: String) {
        lines(estimateId).forEach { line -> store.lineItems.update(line.id) { it.copy(deletedAt = now(), updatedAt = now(), needsSync = true) } }
        store.estimates.update(estimateId) { it.copy(deletedAt = now(), updatedAt = now(), needsSync = true) }
        onChange()
    }

    /** Applies the contractor-approved subset of a refinement and keeps the Q&A in the private notes. */
    fun apply(proposal: RefinementProposal, estimateId: String, current: List<LineItem>, addIndexes: Set<Int>, updateIndexes: Set<Int>) {
        val estimate = store.estimates[estimateId] ?: return
        var position = (current.maxOfOrNull { it.position } ?: -1) + 1
        val added = proposal.adds.withIndex().filter { it.index in addIndexes }.map { makeLine(it.value, estimateId, position++) }
        store.lineItems.putAll(added)
        proposal.updates.withIndex().filter { it.index in updateIndexes && it.value.ref in current.indices }.forEach { (_, update) ->
            store.lineItems.update(current[update.ref].id) { line ->
                line.copy(qty = update.quantity?.let { BigDecimal(it.toString()) } ?: line.qty,
                          unit = update.unit.nilIfBlank() ?: line.unit, updatedAt = now(), needsSync = true)
            }
        }
        val existing = estimate.exclusions?.lines()?.toSet().orEmpty()
        val exclusions = (estimate.exclusions?.let { listOf(it) }.orEmpty() + proposal.exclusions.filter { it !in existing })
            .joinToString("\n").nilIfBlank()
        val qa = proposal.answers.joinToString("\n") { "Q: ${it.question}\nA: ${it.answer}" }
        store.estimates.update(estimateId) {
            it.copy(exclusions = exclusions, openQuestions = OpenQuestion.encode(proposal.remainingQuestions),
                    internalNotes = listOfNotNull(it.internalNotes.nilIfBlank(), qa.nilIfBlank()).joinToString("\n\n"),
                    updatedAt = now(), needsSync = true)
        }
        recalculate(estimateId)
    }

    fun markSent(estimateId: String, language: AppLanguage) {
        store.estimates.update(estimateId) {
            it.copy(status = "sent", sentAt = now(), language = language.code, updatedAt = now(), needsSync = true)
        }
        onChange()
    }

    private fun recalculate(estimateId: String) {
        store.estimates.update(estimateId) { withTotals(it, lines(estimateId)) }
        onChange()
    }

    private fun withTotals(estimate: Estimate, lines: List<LineItem>): Estimate {
        val t = Calculator.totals(lines, taxRate)
        return estimate.copy(subtotal = t.subtotal, tax = t.tax, total = t.total, updatedAt = now(), needsSync = true)
    }

    // MARK: Photos

    fun addPhoto(jpeg: ByteArray, jobId: String): Media {
        val media = Media(orgId = orgId, jobId = jobId, localFileName = photos.save(jpeg))
        store.media.put(media)
        onChange()
        return media
    }

    fun deletePhoto(mediaId: String) {
        val media = store.media.update(mediaId) { it.copy(deletedAt = now(), updatedAt = now(), needsSync = true) } ?: return
        media.localFileName?.let(photos::remove)
        onChange()
    }

    // MARK: Clients

    fun saveClient(client: Client) {
        store.clients.put(client.copy(name = client.name.trim(), phone = client.phone.nilIfBlank(),
                                      email = client.email?.trim()?.lowercase().nilIfBlank(), address = client.address.nilIfBlank(),
                                      notes = client.notes.nilIfBlank(), updatedAt = now(), needsSync = true))
        onChange()
    }

    fun deleteClient(id: String) {
        store.clients.update(id) { it.copy(deletedAt = now(), updatedAt = now(), needsSync = true) }
        onChange()
    }

    // MARK: Jobs

    fun saveJob(job: Job) {
        store.jobs.put(job.copy(title = job.title.trim(), address = job.address.nilIfBlank(), notes = job.notes.nilIfBlank(),
                                updatedAt = now(), needsSync = true))
        onChange()
    }

    fun setStatus(jobId: String, status: String) {
        store.jobs.update(jobId) { if (it.status == status) it else it.copy(status = status, updatedAt = now(), needsSync = true) }
        onChange()
    }

    fun deleteJob(id: String) {
        store.jobs.update(id) { it.copy(deletedAt = now(), updatedAt = now(), needsSync = true) }
        onChange()
    }

    // MARK: Materials

    fun materials(estimateId: String) = store.materials.live.filter { it.estimateId == estimateId }.sortedBy { it.position }

    /** Replaces the AI draft list. Items already bought, and ones the contractor added, are kept. */
    fun replaceMaterials(estimateId: String, list: MaterialsList) {
        val existing = materials(estimateId)
        val kept = existing.filter { it.purchased || it.evidence == "manual" }
        existing.filter { e -> kept.none { it.id == e.id } }
            .forEach { m -> store.materials.update(m.id) { it.copy(deletedAt = now(), updatedAt = now(), needsSync = true) } }
        val keptNames = kept.map { it.nameEn.lowercase() }.toSet()
        var position = (kept.maxOfOrNull { it.position } ?: -1) + 1
        val added = list.materials.filter { it.nameEn.lowercase() !in keptNames }.map { m ->
            MaterialItem(orgId = orgId, estimateId = estimateId, position = position++, nameEn = m.nameEn, nameEs = m.nameEs,
                         category = m.category, qty = m.quantity?.let { BigDecimal(it.toString()) } ?: BigDecimal.ZERO,
                         unit = m.unit ?: "each", searchQuery = m.searchQuery.ifBlank { m.nameEn },
                         evidence = if (m.evidence == "stated") "stated" else "inferred",
                         specifications = m.specifications.joinToString("\n").nilIfBlank(), note = m.noteEn.nilIfBlank())
        }
        store.materials.putAll(added)
        onChange()
    }

    fun togglePurchased(id: String) {
        store.materials.update(id) { it.copy(purchased = !it.purchased, updatedAt = now(), needsSync = true) }
        onChange()
    }

    /** Saves a material (new when `id` is null). Changing name/qty/unit means the contractor confirmed it. */
    fun saveMaterial(id: String?, estimateId: String, nameEn: String, nameEs: String, qty: BigDecimal, unit: String,
                     specifications: String, searchQuery: String) {
        val existing = store.materials[id]
        val base = existing ?: MaterialItem(orgId = orgId, estimateId = estimateId, nameEn = nameEn.trim(),
                                            position = (materials(estimateId).maxOfOrNull { it.position } ?: -1) + 1)
        val changed = existing == null || existing.nameEn != nameEn.trim() || existing.qty.compareTo(qty) != 0 || existing.unit != unit.trim()
        store.materials.put(base.copy(nameEn = nameEn.trim(), nameEs = nameEs.trim(), qty = qty, unit = unit.trim().ifEmpty { "each" },
                                      specifications = specifications.nilIfBlank(), searchQuery = searchQuery.trim().ifEmpty { nameEn.trim() },
                                      evidence = if (changed) "manual" else base.evidence, updatedAt = now(), needsSync = true))
        onChange()
    }

    fun deleteMaterial(id: String) {
        store.materials.update(id) { it.copy(deletedAt = now(), updatedAt = now(), needsSync = true) }
        onChange()
    }

    // MARK: Truck stock (leftovers)

    fun stock() = store.stock.live.filter { it.orgId == orgId }.sortedBy { it.nameEn }

    /** Saves what's left after a job; tops up matching truck items instead of duplicating. Returns how many were saved. */
    fun saveLeftovers(amounts: Map<String, BigDecimal>, items: List<MaterialItem>, estimateId: String): Int {
        var saved = 0
        for (item in items) {
            val amount = amounts[item.id]?.takeIf { it.signum() > 0 } ?: continue
            val match = stock().firstOrNull { StockMatcher.isSame(item.nameEn, item.unit, it) }
            if (match != null) {
                store.stock.update(match.id) { it.copy(qty = it.qty + amount, sourceEstimateId = estimateId, updatedAt = now(), needsSync = true) }
            } else {
                store.stock.put(StockItem(orgId = orgId, nameEn = item.nameEn, nameEs = item.nameEs, category = item.category, qty = amount,
                                          unit = item.unit, specifications = item.specifications, searchQuery = item.searchQuery,
                                          sourceEstimateId = estimateId))
            }
            saved++
        }
        onChange()
        return saved
    }

    /** Takes a material from the truck instead of buying it: marks it bought and subtracts what it needs. */
    fun useFromTruck(stockId: String, materialId: String, usedNote: String) {
        val material = store.materials[materialId] ?: return
        store.stock.update(stockId) { s ->
            val left = (s.qty - (if (material.qty.signum() > 0) material.qty else s.qty)).max(BigDecimal.ZERO)
            s.copy(qty = left, deletedAt = if (left.signum() == 0) now() else null, updatedAt = now(), needsSync = true)
        }
        if (!material.purchased) store.materials.update(materialId) {
            it.copy(purchased = true, note = listOfNotNull(it.note.nilIfBlank(), usedNote).joinToString(" · "), updatedAt = now(), needsSync = true)
        }
        onChange()
    }

    fun saveStock(id: String?, nameEn: String, qty: BigDecimal, unit: String, note: String) {
        val base = store.stock[id] ?: StockItem(orgId = orgId, nameEn = nameEn.trim(), searchQuery = nameEn.trim())
        store.stock.put(base.copy(nameEn = nameEn.trim(), searchQuery = if (base.nameEn != nameEn.trim()) nameEn.trim() else base.searchQuery,
                                  qty = qty, unit = unit.trim().ifEmpty { "each" }, note = note.nilIfBlank(), updatedAt = now(), needsSync = true))
        onChange()
    }

    fun deleteStock(id: String) {
        store.stock.update(id) { it.copy(deletedAt = now(), updatedAt = now(), needsSync = true) }
        onChange()
    }

    // MARK: Tools

    fun tools() = store.tools.live.filter { it.orgId == orgId }.sortedBy { it.nameEn }

    /** Adds approved tools. Each photo is stored once and shared; a quantity of 3 adds three tools. */
    fun addTools(picks: List<ToolPick>, photos: List<ByteArray>): List<Tool> {
        val savedPhotos = mutableMapOf<Int, String>()
        val added = picks.flatMap { pick ->
            if (pick.photoIndex !in savedPhotos && pick.photoIndex in photos.indices) savedPhotos[pick.photoIndex] = this.photos.save(photos[pick.photoIndex])
            List(pick.quantity.coerceIn(1, 50)) {
                Tool(orgId = orgId, nameEn = pick.nameEn.trim(), nameEs = pick.nameEs.trim(), category = pick.category,
                     brand = pick.brand.nilIfBlank(), model = pick.model.nilIfBlank(), serialNumber = pick.serialNumber.nilIfBlank(),
                     photoFileName = savedPhotos[pick.photoIndex])
            }
        }
        store.tools.putAll(added)
        onChange()
        return added
    }

    fun saveTool(tool: Tool, newPhoto: ByteArray? = null) {
        var t = tool.copy(nameEn = tool.nameEn.trim(), nameEs = tool.nameEs.trim(), brand = tool.brand.nilIfBlank(), model = tool.model.nilIfBlank(),
                          serialNumber = tool.serialNumber.nilIfBlank(), holder = tool.holder.nilIfBlank(), notes = tool.notes.nilIfBlank(),
                          updatedAt = now(), needsSync = true)
        val old = store.tools[tool.id]?.photoFileName
        if (newPhoto != null) t = t.copy(photoFileName = photos.save(newPhoto))
        store.tools.put(t)
        if (newPhoto != null && old != null) removeToolPhotoIfUnused(old)
        onChange()
    }

    fun deleteTool(id: String) {
        val tool = store.tools.update(id) { it.copy(deletedAt = now(), updatedAt = now(), needsSync = true) } ?: return
        tool.photoFileName?.let(::removeToolPhotoIfUnused)
        onChange()
    }

    /** People/places tools were lent to, most used first, for one-tap "who has it". */
    fun toolHolders(): List<String> = tools().mapNotNull { it.holder }.groupingBy { it }.eachCount()
        .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key }

    private fun removeToolPhotoIfUnused(name: String) {
        if (tools().none { it.photoFileName == name }) photos.remove(name)
    }

    // MARK: Business

    fun saveOrganization(change: (Organization) -> Organization) {
        store.organizations.update(orgId) { change(it).copy(updatedAt = now(), needsSync = true) }
        onChange()
    }
}
