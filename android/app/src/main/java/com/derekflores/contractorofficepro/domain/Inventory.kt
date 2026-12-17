package com.derekflores.contractorofficepro.domain

import android.net.Uri
import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.api.BackendError
import com.derekflores.contractorofficepro.api.CurrentLine
import com.derekflores.contractorofficepro.api.EstimateService
import com.derekflores.contractorofficepro.api.IdentifiedTool
import com.derekflores.contractorofficepro.api.MaterialsList
import com.derekflores.contractorofficepro.api.MaterialsRequest
import com.derekflores.contractorofficepro.api.ToolsRequest
import com.derekflores.contractorofficepro.media.PhotoStore
import com.derekflores.contractorofficepro.model.AppLanguage
import com.derekflores.contractorofficepro.model.Estimate
import com.derekflores.contractorofficepro.model.LineItem
import com.derekflores.contractorofficepro.model.MaterialItem
import com.derekflores.contractorofficepro.model.StockItem
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID

/**
 * Decides whether a material on a new list is something already on the truck (same rules as the iPhone app).
 * Conservative: sizes/ratings (any word with a digit) must match exactly, so 8 AWG never matches 6 AWG.
 */
object StockMatcher {
    private val stopwords = setOf("a", "an", "the", "of", "for", "in", "with", "and", "to", "de", "la", "el", "los", "las", "para", "con", "y")

    fun tokens(text: String): Set<String> = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+"))
        .filter { it.isNotEmpty() && it !in stopwords }
        .map { if (it.length > 3 && it.endsWith("s") && !it.endsWith("ss")) it.dropLast(1) else it }
        .toSet()

    fun unitFamily(unit: String): String = when (val u = unit.trim().lowercase()) {
        "ft", "feet", "foot", "lf", "linear ft", "linear feet", "pies", "pie" -> "ft"
        "ea", "each", "pc", "pcs", "piece", "pieces", "unit", "units", "pza", "pieza" -> "each"
        "box", "boxes", "caja" -> "box"
        "gal", "gallon", "gallons", "galón" -> "gal"
        else -> u
    }

    fun similarity(a: String, b: String): Double {
        val ta = tokens(a); val tb = tokens(b)
        val sizes = { t: Set<String> -> t.filter { w -> w.any(Char::isDigit) }.toSet() }
        if (ta.isEmpty() || tb.isEmpty() || sizes(ta) != sizes(tb)) return 0.0
        return ta.intersect(tb).size.toDouble() / ta.union(tb).size
    }

    fun isSame(name: String, unit: String, stock: StockItem) =
        unitFamily(unit) == unitFamily(stock.unit) && similarity(name, stock.nameEn) >= 0.75

    fun match(material: MaterialItem, stock: List<StockItem>): StockItem? = stock
        .filter { it.deletedAt == null && it.qty.signum() > 0 && unitFamily(it.unit) == unitFamily(material.unit) }
        .map { it to similarity(material.nameEn, it.nameEn) }
        .filter { it.second >= 0.6 }
        .maxByOrNull { it.second }?.first
}

/** "How much is left?" as big buttons instead of typing. */
enum class LeftoverShare(val fraction: BigDecimal, val title: Int) {
    NONE(BigDecimal.ZERO, R.string.leftovers_none),
    LITTLE(BigDecimal("0.25"), R.string.leftovers_little),
    HALF(BigDecimal("0.5"), R.string.leftovers_half),
    MOST(BigDecimal("0.75"), R.string.leftovers_most),
    ALL(BigDecimal.ONE, R.string.leftovers_all);

    /** Whole units for "each", 2 decimals otherwise. */
    fun amount(qty: BigDecimal, unit: String): BigDecimal {
        val places = if (StockMatcher.unitFamily(unit) == "each") 0 else 2
        return (qty * fraction).setScale(places, RoundingMode.HALF_UP).stripTrailingZeros()
    }
}

object MaterialCategory {
    val order = listOf("electrical", "conduit_fittings", "plumbing", "lumber", "drywall", "paint", "concrete",
                       "hardware", "fixtures", "consumables", "rental", "other")

    fun title(raw: String) = when (raw) {
        "electrical" -> R.string.material_category_electrical
        "conduit_fittings" -> R.string.material_category_conduit
        "plumbing" -> R.string.material_category_plumbing
        "lumber" -> R.string.material_category_lumber
        "drywall" -> R.string.material_category_drywall
        "paint" -> R.string.material_category_paint
        "concrete" -> R.string.material_category_concrete
        "hardware" -> R.string.material_category_hardware
        "fixtures" -> R.string.material_category_fixtures
        "consumables" -> R.string.material_category_consumables
        "rental" -> R.string.material_category_rental
        else -> R.string.material_category_other
    }
}

object ToolCategory {
    val all = listOf("power_tool", "hand_tool", "cutting", "measuring", "tester", "ladder", "plumbing_tool", "safety", "storage", "other")

    fun title(raw: String) = when (raw) {
        "power_tool" -> R.string.tool_category_power
        "hand_tool" -> R.string.tool_category_hand
        "cutting" -> R.string.tool_category_cutting
        "measuring" -> R.string.tool_category_measuring
        "tester" -> R.string.tool_category_tester
        "ladder" -> R.string.tool_category_ladder
        "plumbing_tool" -> R.string.tool_category_plumbing
        "safety" -> R.string.tool_category_safety
        "storage" -> R.string.tool_category_storage
        else -> R.string.tool_category_other
    }
}

/** Store search pages for a material. Links only: no scraping; prices are compared in the store's own site/app. */
enum class Store(val label: String) {
    HOME_DEPOT("Home Depot"), LOWES("Lowe's"), AMAZON("Amazon"), GOOGLE_SHOPPING("Google Shopping");

    fun url(query: String): String? {
        val q = query.trim().takeIf { it.isNotEmpty() } ?: return null
        val e = Uri.encode(q)
        return when (this) {
            HOME_DEPOT -> "https://www.homedepot.com/s/$e"
            LOWES -> "https://www.lowes.com/search?searchTerm=$e"
            AMAZON -> "https://www.amazon.com/s?k=$e"
            GOOGLE_SHOPPING -> "https://www.google.com/search?tbm=shop&q=$e"
        }
    }
}

object ContactLinks {
    private fun digits(number: String?) = number.orEmpty().filter { it.isDigit() || it == '+' }.takeIf { it.isNotEmpty() }
    fun phone(number: String?) = digits(number)?.let { "tel:$it" }
    fun sms(number: String?) = digits(number)?.let { "smsto:$it" }
    fun email(address: String?) = address?.trim()?.takeIf { it.isNotEmpty() }?.let { "mailto:$it" }
    fun maps(address: String?) = address?.trim()?.takeIf { it.isNotEmpty() }?.let { "geo:0,0?q=${Uri.encode(it)}" }
}

/** A tool the AI found in a photo, as the contractor approves it. */
data class ToolPick(
    val id: String = UUID.randomUUID().toString(),
    val photoIndex: Int,
    val nameEn: String,
    val nameEs: String,
    val category: String,
    val brand: String?,
    val model: String?,
    val serialNumber: String?,
    val quantity: Int,
    val note: String,
) {
    companion object {
        fun of(dto: IdentifiedTool, photoOffset: Int = 0) = ToolPick(
            photoIndex = dto.photoIndex + photoOffset, nameEn = dto.nameEn, nameEs = dto.nameEs, category = dto.category,
            brand = dto.brand, model = dto.model, serialNumber = dto.serialNumber, quantity = dto.quantity, note = dto.noteEn)
    }
}

/** Finds tools in photos, five photos per request so each call stays small and fast. */
object ToolFinding {
    const val BATCH = 5

    suspend fun find(photos: List<ByteArray>, language: AppLanguage, service: EstimateService,
                     onProgress: (Int) -> Unit = {}): List<ToolPick> {
        val picks = mutableListOf<ToolPick>()
        for (start in photos.indices step BATCH) {
            val batch = photos.subList(start, minOf(start + BATCH, photos.size))
            val images = batch.mapNotNull(PhotoStore::aiImage)
            if (images.size != batch.size) throw BackendError.Server("image_invalid")
            picks += service.identifyTools(ToolsRequest(images, language.code)).result.tools.map { ToolPick.of(it, start) }
            onProgress(minOf(start + BATCH, photos.size))
        }
        if (picks.isEmpty()) throw BackendError.NothingFound
        return picks
    }
}

object MaterialsDrafting {
    suspend fun draft(estimate: Estimate, lines: List<LineItem>, service: EstimateService): MaterialsList {
        val current = lines.mapIndexed { ref, l -> CurrentLine(ref, l.taskCode, l.descriptionEn, l.qty.takeIf { it.signum() != 0 }?.toDouble(), l.unit) }
        val list = service.materials(MaterialsRequest(estimate.internalNotes.orEmpty(), estimate.language, current)).materialsList
        if (list.materials.isEmpty()) throw BackendError.NothingFound
        return list
    }
}
