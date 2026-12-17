@file:UseSerializers(BigDecimalSerializer::class, InstantSerializer::class)

package com.derekflores.contractorofficepro.model

import com.derekflores.contractorofficepro.util.BigDecimalSerializer
import com.derekflores.contractorofficepro.util.InstantSerializer
import com.derekflores.contractorofficepro.util.now
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/**
 * Local records. Property names map 1:1 to Supabase columns (snake_case), so a record serializes straight to a row.
 * `needsSync` and `localFileName` are device-only and stripped before pushing (see sync/SyncEngine).
 */
interface Record {
    val id: String
    val orgId: String
    val createdAt: Instant
    val updatedAt: Instant
    val serverUpdatedAt: Instant?
    val deletedAt: Instant?
    val needsSync: Boolean
}

fun newId(): String = UUID.randomUUID().toString()

enum class AppLanguage(val code: String) {
    EN("en"), ES("es");

    companion object {
        fun of(code: String?): AppLanguage = entries.firstOrNull { it.code == code } ?: EN
    }
}

@Serializable
data class Organization(
    override val id: String,
    override val orgId: String = id,
    val name: String,
    val cslbLicense: String? = null,
    val address: String? = null,
    val phone: String? = null,
    val email: String? = null,
    val defaultLanguage: String = "en",
    val taxRate: BigDecimal = BigDecimal.ZERO,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val serverUpdatedAt: Instant? = null,
    override val deletedAt: Instant? = null,
    override val needsSync: Boolean = true,
) : Record

@Serializable
data class Member(
    override val id: String,
    override val orgId: String,
    val userId: String? = null,
    val displayName: String,
    val role: String = "owner",
    val preferredLanguage: String = "en",
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val serverUpdatedAt: Instant? = null,
    override val deletedAt: Instant? = null,
    override val needsSync: Boolean = false,
) : Record

@Serializable
data class Client(
    override val id: String = newId(),
    override val orgId: String,
    val name: String,
    val phone: String? = null,
    val email: String? = null,
    val address: String? = null,
    val preferredLanguage: String = "en",
    val smsConsent: String = "unknown",
    val smsConsentAt: Instant? = null,
    @kotlinx.serialization.SerialName("is_senior_65_plus") val isSenior65Plus: Boolean = false,
    val notes: String? = null,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val serverUpdatedAt: Instant? = null,
    override val deletedAt: Instant? = null,
    override val needsSync: Boolean = true,
) : Record

@Serializable
data class Job(
    override val id: String = newId(),
    override val orgId: String,
    val clientId: String? = null,
    val title: String,
    val address: String? = null,
    val status: String = "lead",
    val assignedTo: String? = null,
    val scheduledStart: Instant? = null,
    val scheduledEnd: Instant? = null,
    val notes: String? = null,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val serverUpdatedAt: Instant? = null,
    override val deletedAt: Instant? = null,
    override val needsSync: Boolean = true,
) : Record

@Serializable
data class Estimate(
    override val id: String = newId(),
    override val orgId: String,
    val jobId: String,
    val number: String? = null,
    val status: String = "draft",
    val language: String = "en",
    val subtotal: BigDecimal = BigDecimal.ZERO,
    val tax: BigDecimal = BigDecimal.ZERO,
    val total: BigDecimal = BigDecimal.ZERO,
    val sentAt: Instant? = null,
    /** Private: the contractor's notes. Never on customer documents. */
    val internalNotes: String? = null,
    /** Customer-facing exclusions, one per line. */
    val exclusions: String? = null,
    /** Private: AI questions with tap choices (JSON of OpenQuestion), or legacy one per line. */
    val openQuestions: String? = null,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val serverUpdatedAt: Instant? = null,
    override val deletedAt: Instant? = null,
    override val needsSync: Boolean = true,
) : Record

@Serializable
data class LineItem(
    override val id: String = newId(),
    override val orgId: String,
    val estimateId: String,
    val position: Int = 0,
    val descriptionEn: String = "",
    val descriptionEs: String = "",
    val qty: BigDecimal = BigDecimal.ONE,
    val unit: String = "ea",
    val unitPrice: BigDecimal = BigDecimal.ZERO,
    val taxable: Boolean = true,
    val source: String = "manual",
    val taskCode: String? = null,
    /** contractor / reference / ai_estimate / manual / none */
    val priceSource: String = "manual",
    val priceNote: String? = null,
    val preliminary: Boolean = false,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val serverUpdatedAt: Instant? = null,
    override val deletedAt: Instant? = null,
    override val needsSync: Boolean = true,
) : Record {
    val needsPrice get() = priceSource == "none"
    val needsQuantity get() = qty.signum() == 0
    val isAiBallpark get() = priceSource == "ai_estimate"
    val lineTotal: BigDecimal get() = com.derekflores.contractorofficepro.domain.Calculator.lineTotal(qty, unitPrice)
    fun description(language: AppLanguage) =
        if (language == AppLanguage.ES && descriptionEs.isNotBlank()) descriptionEs else descriptionEn
}

/** Job photo. The image file stays on the phone (localFileName); only metadata syncs. */
@Serializable
data class Media(
    override val id: String = newId(),
    override val orgId: String,
    val jobId: String? = null,
    val kind: String = "photo",
    val storagePath: String? = null,
    val uploadState: String = "pending",
    val capturedAt: Instant = now(),
    val localFileName: String? = null,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val serverUpdatedAt: Instant? = null,
    override val deletedAt: Instant? = null,
    override val needsSync: Boolean = true,
) : Record

/** Your own price for a catalog task ("Save to my price book"). The pricing service uses it as "Your price". */
@Serializable
data class PriceBookItem(
    override val id: String = newId(),
    override val orgId: String,
    val kind: String = "other",
    val nameEn: String,
    val nameEs: String? = null,
    val unit: String = "ea",
    val unitCost: BigDecimal = BigDecimal.ZERO,
    val unitPrice: BigDecimal = BigDecimal.ZERO,
    val markupPct: BigDecimal? = null,
    val category: String? = null,
    val taskCode: String? = null,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val serverUpdatedAt: Instant? = null,
    override val deletedAt: Instant? = null,
    override val needsSync: Boolean = true,
) : Record

/** One line of an estimate's bill of materials (AI draft, contractor-edited). Never priced by the AI. */
@Serializable
data class MaterialItem(
    override val id: String = newId(),
    override val orgId: String,
    val estimateId: String,
    val position: Int = 0,
    val nameEn: String,
    val nameEs: String = "",
    val category: String = "other",
    /** 0 = quantity unknown. */
    val qty: BigDecimal = BigDecimal.ZERO,
    val unit: String = "each",
    /** One spec per line. */
    val specifications: String? = null,
    val searchQuery: String = "",
    /** stated / inferred / manual */
    val evidence: String = "manual",
    val note: String? = null,
    val purchased: Boolean = false,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val serverUpdatedAt: Instant? = null,
    override val deletedAt: Instant? = null,
    override val needsSync: Boolean = true,
) : Record

/** Leftover material on the truck, offered on later materials lists. */
@Serializable
data class StockItem(
    override val id: String = newId(),
    override val orgId: String,
    val nameEn: String,
    val nameEs: String = "",
    val category: String = "other",
    val qty: BigDecimal = BigDecimal.ZERO,
    val unit: String = "each",
    val specifications: String? = null,
    val searchQuery: String = "",
    val sourceEstimateId: String? = null,
    val note: String? = null,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val serverUpdatedAt: Instant? = null,
    override val deletedAt: Instant? = null,
    override val needsSync: Boolean = true,
) : Record

/** A tool the business owns. The photo stays on this phone; text fields sync. */
@Serializable
data class Tool(
    override val id: String = newId(),
    override val orgId: String,
    val nameEn: String,
    val nameEs: String = "",
    val category: String = "other",
    val brand: String? = null,
    val model: String? = null,
    val serialNumber: String? = null,
    /** Who has it / where it is. Null = in the truck. */
    val holder: String? = null,
    val notes: String? = null,
    val photoFileName: String? = null,
    override val createdAt: Instant = now(),
    override val updatedAt: Instant = createdAt,
    override val serverUpdatedAt: Instant? = null,
    override val deletedAt: Instant? = null,
    override val needsSync: Boolean = true,
) : Record
