package com.example.data.remote.source

import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.remote.parser.ElToqueWebParser
import com.example.domain.model.ApiKeyMissingException
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.ParseException
import com.example.domain.model.RateEntry
import com.example.domain.model.RatesDataSource
import com.example.domain.model.WebSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Conector para la API oficial de tasas de elTOQUE (`https://tasas.eltoque.com/v1/trmi`).
 *
 * Supuesto documentado sobre el contrato JSON (verificable con fixtures en pruebas unitarias):
 * - Objeto raíz con `tasas` (`{ "USD": 970.0, ... }`) o `data.rates` si el endpoint devuelve
 *   envoltura `data`.
 * - Fecha de publicación opcional mediante:
 *   1. `timestamp` (Unix epoch en segundos o milisegundos), o
 *   2. `date` / `updated_at` / `published_at` en formato ISO-8601 con zona u offset, o
 *   3. `date` (`YYYY-MM-DD`) junto con `hour`, `minutes`, `seconds` en hora de La Habana.
 * - Si la API omite la fecha de publicación exacta, se usa [fetchedAt] únicamente como referencia
 *   de consulta marcando `isInformalApproximate = true` para no presentar la hora de consulta como
 *   hora exacta de publicación.
 */
@Singleton
class ElToqueApiDataSource @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val preferencesStore: UserPreferencesStore,
    private val json: Json
) : RatesDataSource {

    override val sourceType: DataSourceType = DataSourceType.API

    override suspend fun fetchLatest(forceRefresh: Boolean): FetchOutcome = withContext(Dispatchers.IO) {
        val apiKey = preferencesStore.getApiKeySecret()
        if (apiKey.isNullOrBlank()) {
            throw ApiKeyMissingException(
                "No se ha configurado una API Key de elTOQUE. Configúrala en Ajustes para usar la API oficial."
            )
        }

        val requestBuilder = Request.Builder()
            .url(ENDPOINT_TRMI)
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "application/json")
            .header("Accept-Language", "es")
        if (forceRefresh) {
            requestBuilder.cacheControl(CacheControl.FORCE_NETWORK)
        }

        okHttpClient.newCall(requestBuilder.build()).awaitResponse().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} desde la API oficial de elTOQUE")
            }
            val body = response.body?.string()
                ?.takeIf { it.isNotBlank() }
                ?: throw ParseException("Respuesta JSON vacía desde la API oficial de elTOQUE")
            val fetchedAt = ZonedDateTime.now(ElToqueWebParser.HAVANA)
            val snapshot = parseApiResponse(body = body, fetchedAt = fetchedAt)
            FetchOutcome.Success(snapshot = snapshot)
        }
    }

    internal fun parseApiResponse(
        body: String,
        fetchedAt: ZonedDateTime = ZonedDateTime.now(ElToqueWebParser.HAVANA)
    ): WebSnapshot {
        val element = try {
            json.parseToJsonElement(body)
        } catch (e: SerializationException) {
            throw ParseException("Respuesta JSON malformada desde la API oficial de elTOQUE", e)
        } catch (e: IllegalArgumentException) {
            throw ParseException("Respuesta JSON malformada desde la API oficial de elTOQUE", e)
        }

        val root = element as? JsonObject
            ?: throw ParseException("Se esperaba un objeto JSON en la respuesta de la API de elTOQUE")

        val dataObj = root["data"] as? JsonObject
        val tasasObj = (root["tasas"] as? JsonObject)
            ?: (dataObj?.get("tasas") as? JsonObject)
            ?: (dataObj?.get("rates") as? JsonObject)
            ?: throw ParseException("Campo 'tasas' ausente o con formato no válido en la respuesta de la API de elTOQUE")

        val metadataObj = dataObj ?: root
        val (publishedAt, isApproximate) = extractPublicationTimestamp(metadataObj, fetchedAt)

        var discardedCount = 0
        val entries = mutableListOf<RateEntry>()

        for ((rawCode, valueEl) in tasasObj.entries) {
            val code = rawCode.trim().uppercase()
            if (code.isBlank() || code == "CUP") {
                discardedCount++
                continue
            }
            val primitive = valueEl as? JsonPrimitive
            val cup = primitive
                ?.takeIf { !it.isString || it.content.trim().toDoubleOrNull() != null }
                ?.doubleOrNull
            if (cup == null || !cup.isFinite() || cup <= 0.0) {
                discardedCount++
                continue
            }
            entries.add(
                RateEntry(
                    code = code,
                    name = DEFAULT_NAMES[code] ?: code,
                    cup = cup,
                    delta24h = null,
                    timestamp = publishedAt,
                    source = DataSourceType.API.id,
                    isApproximateTimestamp = isApproximate
                )
            )
        }

        if (entries.isEmpty()) {
            throw ParseException(
                "La API oficial de elTOQUE no devolvió ninguna tasa válida " +
                    "(se descartaron $discardedCount valores inválidos o no positivos)."
            )
        }

        return WebSnapshot(
            informal = entries,
            formal = emptyList(),
            source = DataSourceType.API,
            informalTimestamp = publishedAt,
            formalTimestamp = null,
            isInformalApproximate = isApproximate,
            isFormalApproximate = false,
            fetchedAt = fetchedAt
        )
    }

    private fun extractPublicationTimestamp(
        obj: JsonObject,
        fetchedAt: ZonedDateTime
    ): Pair<ZonedDateTime, Boolean> {
        // 1. Unix epoch numérico (timestamp en segundos o milisegundos)
        val rawTimestamp = (obj["timestamp"] as? JsonPrimitive)
        if (rawTimestamp != null && !rawTimestamp.isString) {
            val epoch = rawTimestamp.longOrNull
            if (epoch != null && epoch > 0L) {
                val instant = if (epoch < 10_000_000_000L) {
                    Instant.ofEpochSecond(epoch)
                } else {
                    Instant.ofEpochMilli(epoch)
                }
                return instant.atZone(ElToqueWebParser.HAVANA) to false
            }
        }

        // 2. Cadena ISO-8601 con zona/offset en published_at, updated_at, timestamp o date
        val isoCandidates = listOfNotNull(
            (obj["published_at"] as? JsonPrimitive)?.takeIf { it.isString }?.content,
            (obj["updated_at"] as? JsonPrimitive)?.takeIf { it.isString }?.content,
            (obj["timestamp"] as? JsonPrimitive)?.takeIf { it.isString }?.content,
            (obj["date"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        )
        for (candidate in isoCandidates) {
            val trimmed = candidate.trim()
            if (trimmed.contains('T')) {
                val parsed = runCatching {
                    ZonedDateTime.parse(trimmed, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                        .withZoneSameInstant(ElToqueWebParser.HAVANA)
                }.getOrNull() ?: runCatching {
                    Instant.parse(trimmed).atZone(ElToqueWebParser.HAVANA)
                }.getOrNull()
                if (parsed != null) return parsed to false
            }
        }

        // 3. Fecha calendario YYYY-MM-DD + hour / minutes / seconds opcionales en hora de La Habana
        val rawDate = (obj["date"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
        if (!rawDate.isNullOrBlank()) {
            val localDate = runCatching { LocalDate.parse(rawDate) }.getOrNull()
            if (localDate != null) {
                val hour = (obj["hour"] as? JsonPrimitive)?.intOrNull
                val minutes = (obj["minutes"] as? JsonPrimitive)?.intOrNull ?: 0
                val seconds = (obj["seconds"] as? JsonPrimitive)?.intOrNull ?: 0
                if (hour != null && hour in 0..23 && minutes in 0..59 && seconds in 0..59) {
                    val exact = ZonedDateTime.of(
                        localDate,
                        LocalTime.of(hour, minutes, seconds),
                        ElToqueWebParser.HAVANA
                    )
                    return exact to false
                }
                // Solo existe fecha calendario sin hora de publicación: se marca aproximada
                val dateOnly = ZonedDateTime.of(localDate, LocalTime.MIDNIGHT, ElToqueWebParser.HAVANA)
                return dateOnly to true
            }
        }

        // 4. Sin fecha de publicación en la respuesta: usar hora de consulta marcada como aproximada
        return fetchedAt to true
    }

    companion object {
        const val ENDPOINT_TRMI = "https://tasas.eltoque.com/v1/trmi"

        private val DEFAULT_NAMES = mapOf(
            "USD" to "Dólar Estadounidense",
            "EUR" to "Euro",
            "MLC" to "Moneda Libremente Convertible",
            "CAD" to "Dólar Canadiense",
            "MXN" to "Peso Mexicano",
            "ZELLE" to "Zelle",
            "CLA" to "Clásica",
            "USDT" to "Tether (USDT)",
            "GBP" to "Libra Esterlina",
            "CHF" to "Franco Suizo",
            "BTC" to "Bitcoin",
            "TRX" to "TRON"
        )
    }
}
