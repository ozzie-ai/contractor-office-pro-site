package com.derekflores.contractorofficepro.domain

import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.model.AppLanguage
import com.derekflores.contractorofficepro.model.LineItem
import com.derekflores.contractorofficepro.util.cents
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.math.BigDecimal

/** Deterministic estimate math (LLMs interpret, code computes). Lines round to cents; tax on the taxable subtotal. */
object Calculator {
    data class Totals(val subtotal: BigDecimal, val tax: BigDecimal, val total: BigDecimal)

    fun lineTotal(qty: BigDecimal, unitPrice: BigDecimal): BigDecimal = (qty * unitPrice).cents()

    fun totals(lines: List<LineItem>, taxRate: BigDecimal): Totals {
        val live = lines.filter { it.deletedAt == null }
        val subtotal = live.fold(BigDecimal.ZERO.cents()) { sum, l -> sum + l.lineTotal }
        val taxable = live.filter { it.taxable }.fold(BigDecimal.ZERO) { sum, l -> sum + l.lineTotal }
        val tax = (taxable * taxRate).cents()
        return Totals(subtotal, tax, subtotal + tax)
    }
}

/** A question the AI couldn't answer, with tap-to-answer choices. Same JSON as the iPhone app. */
@Serializable
data class OpenQuestion(val question: String, val choices: List<String> = emptyList()) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun decode(stored: String?): List<OpenQuestion> {
            val text = stored?.trim().orEmpty()
            if (text.isEmpty()) return emptyList()
            if (text.startsWith("[")) runCatching {
                return json.decodeFromString(ListSerializer(serializer()), text)
            }
            return text.lines().filter { it.isNotBlank() }.map { OpenQuestion(it) }
        }

        fun encode(questions: List<OpenQuestion>): String? {
            val kept = questions.filter { it.question.isNotBlank() }
            return if (kept.isEmpty()) null else json.encodeToString(ListSerializer(serializer()), kept)
        }
    }
}

sealed interface Readiness {
    data object Ready : Readiness
    data object Empty : Readiness
    data class Missing(val prices: Int, val quantities: Int) : Readiness

    companion object {
        fun check(lines: List<LineItem>): Readiness {
            if (lines.isEmpty()) return Empty
            val prices = lines.count { it.needsPrice }
            val quantities = lines.count { it.needsQuantity }
            return if (prices + quantities == 0) Ready else Missing(prices, quantities)
        }

        fun unconfirmedAiPrices(lines: List<LineItem>) = lines.count { it.isAiBallpark }
    }
}

/** The kind of work, picked with one big tile. Sent to the AI as a hint and used to name the job. */
enum class Trade(val code: String, val title: Int, val picks: List<Int>) {
    ELECTRICAL("electrical", R.string.trade_electrical, listOf(R.string.pick_panel_upgrade, R.string.pick_ev_charger,
        R.string.pick_outlets, R.string.pick_gfci, R.string.pick_recessed_lights, R.string.pick_ceiling_fan,
        R.string.pick_breaker, R.string.pick_permit)),
    PLUMBING("plumbing", R.string.trade_plumbing, listOf(R.string.pick_water_heater, R.string.pick_faucet,
        R.string.pick_toilet, R.string.pick_leak, R.string.pick_drain, R.string.pick_disposal, R.string.pick_shower_valve)),
    PAINTING("painting", R.string.trade_painting, listOf(R.string.pick_interior_walls, R.string.pick_ceilings,
        R.string.pick_exterior, R.string.pick_trim_doors, R.string.pick_cabinets, R.string.pick_patch_repair)),
    CONCRETE("concrete", R.string.trade_concrete, listOf(R.string.pick_slab, R.string.pick_driveway,
        R.string.pick_sidewalk, R.string.pick_patio, R.string.pick_demolition, R.string.pick_footings)),
    HANDYMAN("handyman", R.string.trade_handyman, listOf(R.string.pick_drywall_patch, R.string.pick_door_repair,
        R.string.pick_tv_mount, R.string.pick_shelves, R.string.pick_fence_repair, R.string.pick_small_fixes)),
    REMODEL("remodel", R.string.trade_remodel, listOf(R.string.pick_bathroom, R.string.pick_kitchen,
        R.string.pick_flooring, R.string.pick_tile, R.string.pick_demolition, R.string.pick_cabinets)),
    CLEANING("cleaning", R.string.trade_cleaning, listOf(R.string.pick_house_clean, R.string.pick_office_clean,
        R.string.pick_move_out, R.string.pick_after_construction, R.string.pick_deep_clean, R.string.pick_windows)),
}

object NoteComposer {
    /** Appends a phrase or dictated words without overwriting what's there. */
    fun append(piece: String, existing: String): String {
        val add = piece.trim()
        if (add.isEmpty()) return existing
        val base = existing.trimEnd()
        if (base.isEmpty()) return add
        return when {
            base.endsWith(",") -> "$base $add"
            base.last() in ".!?" -> "$base $add"
            else -> "$base, $add"
        }
    }
}

/** Customer-facing unit names (the AI and catalog use English units). */
fun unitLabel(unit: String, language: AppLanguage): String {
    if (language != AppLanguage.ES) return unit
    val map = mapOf("each" to "pza", "ea" to "pza", "job" to "trabajo", "linear ft" to "pies lin.", "ft" to "pies",
        "feet" to "pies", "sq ft" to "pies²", "cu yd" to "yd³", "hr" to "h", "hour" to "h", "hours" to "h",
        "day" to "día", "days" to "días")
    return map[unit.lowercase()] ?: unit
}
