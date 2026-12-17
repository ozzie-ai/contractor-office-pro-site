package com.derekflores.contractorofficepro.util

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonNamingStrategy
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** snake_case on the wire and on disk, same column names as the Supabase tables and the backend API. */
@OptIn(ExperimentalSerializationApi::class)
val AppJson = Json {
    namingStrategy = JsonNamingStrategy.SnakeCase
    ignoreUnknownKeys = true
    explicitNulls = true
    encodeDefaults = true
    coerceInputValues = true
}

/** Backend requests omit nulls (like the iOS encoder); responses tolerate extra fields. */
@OptIn(ExperimentalSerializationApi::class)
val ApiJson = Json {
    namingStrategy = JsonNamingStrategy.SnakeCase
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
}

/** Exact decimals: written as JSON numbers, read from numbers or strings ("2100.00"). */
object BigDecimalSerializer : KSerializer<BigDecimal> {
    override val descriptor = PrimitiveSerialDescriptor("BigDecimal", PrimitiveKind.STRING)

    @OptIn(ExperimentalSerializationApi::class)
    override fun serialize(encoder: Encoder, value: BigDecimal) {
        if (encoder is JsonEncoder) encoder.encodeJsonElement(JsonUnquotedLiteral(value.toPlainString()))
        else encoder.encodeString(value.toPlainString())
    }

    override fun deserialize(decoder: Decoder): BigDecimal =
        if (decoder is JsonDecoder) BigDecimal((decoder.decodeJsonElement() as JsonPrimitive).content)
        else BigDecimal(decoder.decodeString())
}

/** ISO-8601 with milliseconds (the server stores ms; the LWW guard compares them). */
object InstantSerializer : KSerializer<Instant> {
    override val descriptor = PrimitiveSerialDescriptor("Instant", PrimitiveKind.STRING)
    private val format = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

    fun format(value: Instant): String = format.format(value.roundToMillis())
    fun parse(text: String): Instant = OffsetDateTime.parse(text).toInstant()

    override fun serialize(encoder: Encoder, value: Instant) = encoder.encodeString(format(value))
    override fun deserialize(decoder: Decoder): Instant = parse(decoder.decodeString())
}

/** Rounds half-up to whole milliseconds, so a timestamp survives the round trip to the server unchanged. */
fun Instant.roundToMillis(): Instant {
    val millis = plusNanos(500_000).truncatedTo(ChronoUnit.MILLIS)
    return millis
}

fun now(): Instant = Instant.now().roundToMillis()

fun BigDecimal.cents(): BigDecimal = setScale(2, RoundingMode.HALF_UP)

fun String?.nilIfBlank(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
