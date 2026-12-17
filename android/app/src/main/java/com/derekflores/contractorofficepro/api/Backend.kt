@file:UseSerializers(BigDecimalSerializer::class)

package com.derekflores.contractorofficepro.api

import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.domain.OpenQuestion
import com.derekflores.contractorofficepro.util.ApiJson
import com.derekflores.contractorofficepro.util.BigDecimalSerializer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.math.BigDecimal
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

// Wire types: snake_case, same as backend/app/schemas.py and the iPhone app.

@Serializable
data class ImageBody(val contentType: String, val dataBase64: String)

@Serializable
data class InterpretRequest(val description: String, val language: String?, val tradeHint: String?,
                            val images: List<ImageBody> = emptyList())

@Serializable
data class WorkTask(
    val taskCode: String? = null,
    val category: String? = null,
    val descriptionEn: String,
    val descriptionEs: String = "",
    val quantity: Double? = null,
    val unit: String? = null,
    val specifications: List<String>? = null,
    val status: String? = null,
    val evidence: String? = null,
)

@Serializable
data class Interpretation(
    val trade: String = "other",
    val projectSummaryEn: String = "",
    val projectSummaryEs: String = "",
    val tasks: List<WorkTask> = emptyList(),
    val excludedWork: List<String> = emptyList(),
    val futureWork: List<String> = emptyList(),
    val unknownDetails: List<String> = emptyList(),
    val questions: List<OpenQuestion>? = null,
) {
    val openQuestions get() = questions ?: unknownDetails.map { OpenQuestion(it) }
}

@Serializable
data class InterpretResponse(val interpretation: Interpretation)

@Serializable
data class PriceRequest(val tasks: List<WorkTask>, val aiBallpark: Boolean = true)

@Serializable
data class PricedLine(
    val taskCode: String? = null,
    val descriptionEn: String,
    val descriptionEs: String = "",
    val quantity: BigDecimal? = null,
    val unit: String? = null,
    val unitPrice: BigDecimal? = null,
    val lineTotal: BigDecimal? = null,
    val priceSource: String = "none",
    val preliminary: Boolean = true,
    val sourceName: String? = null,
    val appliesTo: String? = null,
    val note: String? = null,
    val needs: List<String> = emptyList(),
    /** AI ballpark lines only: how the unit price was built (per unit, before markup). */
    val breakdown: PriceBreakdown? = null,
)

@Serializable
data class PriceBreakdown(val laborHours: BigDecimal, val laborRate: BigDecimal, val materialCost: BigDecimal,
                          val equipmentCost: BigDecimal, val markupFactor: BigDecimal)

@Serializable
data class PriceResponse(val lines: List<PricedLine>, val subtotal: BigDecimal = BigDecimal.ZERO)

@Serializable
data class CurrentLine(val ref: Int, val taskCode: String?, val descriptionEn: String, val quantity: Double?, val unit: String?)

@Serializable
data class QuestionAnswer(val question: String, val answer: String)

@Serializable
data class RefineRequest(val notes: String, val language: String?, val currentLines: List<CurrentLine>,
                         val answers: List<QuestionAnswer>)

@Serializable
data class LineUpdate(val ref: Int, val quantity: Double? = null, val unit: String? = null, val reasonEn: String = "")

@Serializable
data class Refinement(
    val add: List<WorkTask> = emptyList(),
    val update: List<LineUpdate> = emptyList(),
    val exclusions: List<String> = emptyList(),
    val remainingQuestions: List<String> = emptyList(),
    val remaining: List<OpenQuestion>? = null,
) {
    val openQuestions get() = remaining ?: remainingQuestions.map { OpenQuestion(it) }
}

@Serializable
data class RefineResponse(val changes: Refinement)

/** Errors the UI can explain in plain words. Codes match backend/app/errors.py. */
sealed class BackendError(val messageRes: Int) : Exception() {
    data object Offline : BackendError(R.string.ai_error_offline)
    data object SignedOut : BackendError(R.string.ai_error_signed_out)
    data object Busy : BackendError(R.string.ai_error_busy)
    data object TimedOut : BackendError(R.string.ai_error_timeout)
    data object NothingFound : BackendError(R.string.ai_error_nothing_found)
    data class Server(val code: String) : BackendError(R.string.ai_error_generic)

    companion object {
        fun from(code: String): BackendError = when (code) {
            "access_denied", "no_business" -> SignedOut
            "ai_rate_limited", "rate_limited", "transcription_rate_limited" -> Busy
            "ai_timeout", "transcription_timeout" -> TimedOut
            else -> Server(code)
        }
    }
}

@Serializable
data class MaterialsRequest(val notes: String, val language: String?, val lines: List<CurrentLine>)

@Serializable
data class Material(
    val nameEn: String,
    val nameEs: String = "",
    val category: String = "other",
    val quantity: Double? = null,
    val unit: String? = null,
    val specifications: List<String> = emptyList(),
    val forRefs: List<Int> = emptyList(),
    val searchQuery: String = "",
    val evidence: String = "inferred",
    val noteEn: String = "",
)

@Serializable
data class MaterialsList(val materials: List<Material> = emptyList(), val assumptions: List<String> = emptyList(),
                         val questions: List<String> = emptyList())

@Serializable
data class MaterialsResponse(val materialsList: MaterialsList)

@Serializable
data class ToolsRequest(val images: List<ImageBody>, val language: String?)

@Serializable
data class IdentifiedTool(
    val photoIndex: Int,
    val nameEn: String,
    val nameEs: String = "",
    val brand: String? = null,
    val model: String? = null,
    val serialNumber: String? = null,
    val category: String = "other",
    val quantity: Int = 1,
    val noteEn: String = "",
)

@Serializable
data class ToolsList(val tools: List<IdentifiedTool> = emptyList())

@Serializable
data class ToolsResponse(val result: ToolsList)

interface EstimateService {
    suspend fun interpret(request: InterpretRequest): InterpretResponse
    suspend fun price(request: PriceRequest): PriceResponse
    suspend fun refine(request: RefineRequest): RefineResponse
    suspend fun materials(request: MaterialsRequest): MaterialsResponse
    suspend fun identifyTools(request: ToolsRequest): ToolsResponse
}

/** The hosted backend. Every call carries the user's Supabase access token; no keys live in the app. */
class BackendClient(private val baseUrl: String, private val accessToken: suspend () -> String) : EstimateService {
    override suspend fun interpret(request: InterpretRequest): InterpretResponse =
        post("v1/interpret", ApiJson.encodeToString(InterpretRequest.serializer(), request)) {
            ApiJson.decodeFromString(InterpretResponse.serializer(), it)
        }

    override suspend fun price(request: PriceRequest): PriceResponse =
        post("v1/estimate/price", ApiJson.encodeToString(PriceRequest.serializer(), request)) {
            ApiJson.decodeFromString(PriceResponse.serializer(), it)
        }

    override suspend fun refine(request: RefineRequest): RefineResponse =
        post("v1/refine", ApiJson.encodeToString(RefineRequest.serializer(), request)) {
            ApiJson.decodeFromString(RefineResponse.serializer(), it)
        }

    override suspend fun materials(request: MaterialsRequest): MaterialsResponse =
        post("v1/materials", ApiJson.encodeToString(MaterialsRequest.serializer(), request)) {
            ApiJson.decodeFromString(MaterialsResponse.serializer(), it)
        }

    override suspend fun identifyTools(request: ToolsRequest): ToolsResponse =
        post("v1/tools/identify", ApiJson.encodeToString(ToolsRequest.serializer(), request)) {
            ApiJson.decodeFromString(ToolsResponse.serializer(), it)
        }

    private suspend fun <T> post(path: String, body: String, decode: (String) -> T): T = withContext(Dispatchers.IO) {
        val token = try { accessToken() } catch (e: Exception) { throw BackendError.SignedOut }
        val connection = (URL("${baseUrl.trimEnd('/')}/$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 90_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray()) }
            val status = connection.responseCode
            val text = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status != 200) {
                val code = runCatching {
                    ApiJson.parseToJsonElement(text).let { (it as JsonObject)["error"]!!.jsonPrimitive.content }
                }.getOrDefault("http_$status")
                throw BackendError.from(code)
            }
            try { decode(text) } catch (e: Exception) { throw BackendError.Server("invalid_response") }
        } catch (e: SocketTimeoutException) {
            throw BackendError.TimedOut
        } catch (e: IOException) {
            throw BackendError.Offline
        } finally {
            connection.disconnect()
        }
    }
}
