package com.example.data.remote.source

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import com.example.data.remote.parser.HtmlExtractionUtils
import com.example.domain.model.AlertCurrencies
import com.example.domain.model.ApiDataStatus
import com.example.domain.model.BankRate
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.ParseException
import com.example.domain.model.RateEntry
import com.example.domain.model.RatesDataSource
import com.example.domain.model.WebSnapshot
import com.example.util.HavanaTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.CacheControl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

class WorkerApiException(
    val httpCode: Int?,
    val apiStatus: ApiDataStatus = ApiDataStatus.UNAVAILABLE,
    val retryAfterSeconds: Long? = null,
    val errorCode: String? = null,
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)

data class WorkerSyncMeta(
    val status: ApiDataStatus,
    val stale: Boolean,
    val lastError: String?,
    val lastSuccessfulFetchMillis: Long?,
    val refreshIntervalSeconds: Int,
    val requestedHistoryDays: Int? = null,
    val availableHistoryDays: Int? = null
)

data class WorkerHistoryPayload(
    val entries: List<RateEntry>,
    val requestedDays: Int,
    val availableDays: Int?,
    val lastDailySnapshotDate: LocalDate?,
    val status: ApiDataStatus,
    val stale: Boolean
)

data class WorkerFormalPayload(
    val rates: List<BankRate>,
    val timestamp: ZonedDateTime?,
    val isApproximate: Boolean
)

data class WorkerRatesResult(
    val snapshot: WebSnapshot,
    val meta: WorkerSyncMeta,
    val historyPayload: WorkerHistoryPayload?
)

/**
 * Cliente público de la API de TasasCUP (`https://tasascup-api.appmovilhabana.workers.dev`).
 * No requiere autenticación ni envía claves o cabeceras Authorization.
 */
@Singleton
open class TasasCupApiDataSource(
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val clockNow: () -> ZonedDateTime = { ZonedDateTime.now(HavanaTime.ZONE_ID) },
    private val delayMillis: suspend (Long) -> Unit = { delay(it) }
) : RatesDataSource {

    private var workerContext: Context? = null
    private val workerTransport by lazy { workerContext?.let { WorkerTransport.create(it, okHttpClient) } }

    @Inject
    constructor(
        okHttpClient: OkHttpClient,
        json: Json,
        @ApplicationContext context: Context
    ) : this(
        okHttpClient = okHttpClient,
        json = json,
        baseUrl = DEFAULT_BASE_URL
    ) {
        workerContext = context.applicationContext
    }

    override val sourceType: DataSourceType = DataSourceType.API

    override suspend fun fetchLatest(forceRefresh: Boolean): FetchOutcome {
        val result = fetchRatesAndHistory(
            includeHistory = true,
            historyDays = DEFAULT_HISTORY_DAYS,
            forceRefresh = forceRefresh
        )
        return FetchOutcome.Success(snapshot = result.snapshot)
    }

    open suspend fun fetchRatesAndHistory(
        includeHistory: Boolean,
        historyDays: Int = DEFAULT_HISTORY_DAYS,
        forceRefresh: Boolean = false
    ): WorkerRatesResult = withContext(Dispatchers.IO) {
        val fetchedAt = clockNow().withZoneSameInstant(HavanaTime.ZONE_ID)
        val ratesBody = executeGetJson(
            url = "${baseUrl.trimEnd('/')}/api/v1/rates",
            forceRefresh = forceRefresh
        )
        val ratesDto = try {
            decodeRatesResponse(ratesBody)
        } catch (e: ParseException) {
            WorkerNetworkDiagnostics.record("/api/v1/rates JSON_INVALID")
            throw e
        }
        val status = ApiDataStatus.fromWire(ratesDto.status)
        if (!ratesDto.success || status == ApiDataStatus.UNAVAILABLE) {
            WorkerNetworkDiagnostics.record("/api/v1/rates DATA_UNAVAILABLE")
            throw WorkerApiException(
                httpCode = null,
                apiStatus = status,
                errorCode = ratesDto.lastError,
                message = "La fuente principal no está disponible"
            )
        }

        val historyPayload = if (includeHistory) {
            try {
                fetchHistoryInternal(days = normalizeHistoryDays(historyDays), forceRefresh = forceRefresh)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }

        val snapshot = try {
            mapRatesToSnapshot(dto = ratesDto, historyPayload = historyPayload, fetchedAt = fetchedAt)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            WorkerNetworkDiagnostics.record("/api/v1/rates DATA_INVALID:${e.javaClass.simpleName}")
            throw e
        }
        WorkerNetworkDiagnostics.record("/api/v1/rates DATA_VALID status=${status.wireValue} publication=${snapshot.informalTimestamp.toInstant()}")
        val meta = WorkerSyncMeta(
            status = status,
            stale = ratesDto.stale || status == ApiDataStatus.STALE,
            lastError = ratesDto.lastError,
            lastSuccessfulFetchMillis = parseIsoInstantMillis(ratesDto.lastSuccessfulFetch),
            refreshIntervalSeconds = ratesDto.refreshInterval?.coerceIn(60, 24 * 3600)
                ?: DEFAULT_REFRESH_INTERVAL_SECONDS,
            requestedHistoryDays = historyPayload?.requestedDays,
            availableHistoryDays = historyPayload?.availableDays
        )
        WorkerRatesResult(
            snapshot = snapshot,
            meta = meta,
            historyPayload = historyPayload
        )
    }

    open suspend fun fetchHistory(
        days: Int = DEFAULT_HISTORY_DAYS,
        forceRefresh: Boolean = false
    ): WorkerHistoryPayload = withContext(Dispatchers.IO) {
        fetchHistoryInternal(days = normalizeHistoryDays(days), forceRefresh = forceRefresh)
    }

    open suspend fun fetchStatus(forceRefresh: Boolean = true): WorkerSyncMeta = withContext(Dispatchers.IO) {
        val raw = executeGetJson(
            url = "${baseUrl.trimEnd('/')}/api/v1/status",
            forceRefresh = forceRefresh,
            allowErrorBodyFor503 = true
        )
        val dto = try {
            json.decodeFromString(TasasCupStatusResponse.serializer(), raw)
        } catch (se: SerializationException) {
            throw ParseException("Respuesta de estado inválida", se)
        }
        val status = ApiDataStatus.fromWire(dto.status)
        WorkerSyncMeta(
            status = status,
            stale = dto.stale || status == ApiDataStatus.STALE,
            lastError = dto.lastError,
            lastSuccessfulFetchMillis = parseIsoInstantMillis(dto.lastSuccessfulFetch),
            refreshIntervalSeconds = dto.refreshInterval?.coerceIn(60, 24 * 3600)
                ?: DEFAULT_REFRESH_INTERVAL_SECONDS
        )
    }

    open suspend fun fetchFormal(forceRefresh: Boolean = false): WorkerFormalPayload = withContext(Dispatchers.IO) {
        val fetchedAt = clockNow().withZoneSameInstant(HavanaTime.ZONE_ID)
        val raw = executeGetJson(
            url = "${baseUrl.trimEnd('/')}/api/v1/formal",
            forceRefresh = forceRefresh
        )
        val dto = try {
            json.decodeFromString(TasasCupFormalResponse.serializer(), raw)
        } catch (se: SerializationException) {
            throw ParseException("Respuesta de mercado formal inválida", se)
        }

        val queryDate = parseLocalDate(dto.fechaConsulta)
        val bankRates = mutableListOf<BankRate>()
        var latestInstitutionTs: ZonedDateTime? = null
        var anyApproximate = false

        for (inst in dto.instituciones) {
            val baseName = inst.nombre?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val modality = inst.modalidad?.trim().orEmpty()
            val entityName = if (modality.isNotEmpty()) "$baseName ($modality)" else baseName

            val instDate = parseLocalDate(inst.fecha)
            val instTs = when {
                instDate != null -> {
                    val instant = HavanaTime.localDateTimeToInstant(instDate.atStartOfDay())
                    instant.atZone(HavanaTime.displayZoneFor(instant))
                }
                queryDate != null -> {
                    val instant = HavanaTime.localDateTimeToInstant(queryDate.atStartOfDay())
                    instant.atZone(HavanaTime.displayZoneFor(instant))
                }
                else -> fetchedAt
            }
            val instApprox = instDate == null
            if (instApprox) anyApproximate = true
            if (latestInstitutionTs == null || instTs.isAfter(latestInstitutionTs)) {
                latestInstitutionTs = instTs
            }

            for ((rawCode, pair) in inst.tasas) {
                val code = AlertCurrencies.normalizeCode(rawCode)
                if (code.isEmpty()) continue
                val buy = pair.compra
                val sell = pair.venta
                if (buy == null || !buy.isFinite() || buy <= 0.0) continue
                if (sell == null || !sell.isFinite() || sell <= 0.0) continue
                bankRates += BankRate(
                    entity = entityName,
                    currency = code,
                    buy = buy,
                    buyDelta = null,
                    sell = sell,
                    sellDelta = null,
                    timestamp = instTs,
                    isApproximateTimestamp = instApprox
                )
            }
        }

        WorkerFormalPayload(
            rates = bankRates,
            timestamp = latestInstitutionTs ?: queryDate?.let {
                val instant = HavanaTime.localDateTimeToInstant(it.atStartOfDay())
                instant.atZone(HavanaTime.displayZoneFor(instant))
            },
            isApproximate = anyApproximate || latestInstitutionTs == null
        )
    }

    open suspend fun checkHealth(): Boolean = withContext(Dispatchers.IO) {
        try {
            val raw = executeGetJson(
                url = "${baseUrl.trimEnd('/')}/health",
                forceRefresh = true
            )
            val dto = json.decodeFromString(TasasCupHealthResponse.serializer(), raw)
            dto.success
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            false
        }
    }

    private suspend fun fetchHistoryInternal(days: Int, forceRefresh: Boolean): WorkerHistoryPayload {
        val url = "${baseUrl.trimEnd('/')}/api/v1/history"
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("days", days.toString())
            .build()
            .toString()

        val raw = executeGetJson(url = url, forceRefresh = forceRefresh)
        val dto = try {
            json.decodeFromString(TasasCupHistoryResponse.serializer(), raw)
        } catch (se: SerializationException) {
            throw ParseException("Respuesta de historial inválida", se)
        }
        val status = ApiDataStatus.fromWire(dto.status)
        if (!dto.success) {
            throw WorkerApiException(
                httpCode = null,
                apiStatus = if (status == ApiDataStatus.UNKNOWN) ApiDataStatus.UNAVAILABLE else status,
                errorCode = dto.lastError,
                message = "No se pudo obtener el historial"
            )
        }

        val entries = mutableListOf<RateEntry>()
        for (currencyDto in dto.currencies) {
            val code = currencyDto.moneda?.let(AlertCurrencies::normalizeCode)?.takeIf { it.isNotEmpty() } ?: continue
            val displayName = currencyDto.nombre?.trim()?.takeIf { it.isNotEmpty() }
                ?: HtmlExtractionUtils.DEFAULT_CURRENCY_NAMES[code]
                ?: code
            val tipo = currencyDto.tipo?.trim()?.takeIf { it.isNotEmpty() }

            val validByDate = sortedMapOf<LocalDate, Pair<Double, String?>>()
            for (dayDto in currencyDto.dias) {
                val date = parseLocalDate(dayDto.fecha) ?: continue
                val value = dayDto.valor ?: continue
                if (!value.isFinite() || value <= 0.0) continue
                validByDate[date] = value to dayDto.calculo?.trim()?.takeIf { it.isNotEmpty() }
            }

            for ((date, valueAndCalc) in validByDate) {
                val (value, calculo) = valueAndCalc
                val prevDay = validByDate[date.minusDays(1)]?.first
                val delta = if (prevDay != null && prevDay.isFinite() && prevDay > 0.0) {
                    value - prevDay
                } else {
                    null
                }
                val entryInstant = HavanaTime.localDateTimeToInstant(date.atTime(DAILY_SNAPSHOT_TIME))
                entries += RateEntry(
                    code = code,
                    name = displayName,
                    cup = value,
                    delta24h = delta,
                    timestamp = entryInstant.atZone(HavanaTime.displayZoneFor(entryInstant)),
                    source = DataSourceType.API.id,
                    isApproximateTimestamp = true,
                    tipo = tipo,
                    calculo = calculo
                )
            }
        }

        val requested = dto.days ?: days
        val available = dto.availableDays
            ?: entries.map { HavanaTime.localDateFor(it.timestamp.toInstant()) }
                .distinct()
                .size
                .takeIf { it > 0 }

        return WorkerHistoryPayload(
            entries = entries,
            requestedDays = requested,
            availableDays = available,
            lastDailySnapshotDate = parseLocalDate(dto.lastDailySnapshot),
            status = status,
            stale = dto.stale || status == ApiDataStatus.STALE
        )
    }

    private fun mapRatesToSnapshot(
        dto: TasasCupRatesResponse,
        historyPayload: WorkerHistoryPayload?,
        fetchedAt: ZonedDateTime
    ): WebSnapshot {
        val (publicationTs, isApproximate) = resolvePublicationTimestamp(dto, fetchedAt)
        val currentLocalDate = HavanaTime.localDateFor(publicationTs.toInstant())
        val prevDayDate = currentLocalDate.minusDays(1)

        // Índice de valores válidos del día anterior (en America/Havana) para calcular delta24h real.
        val previousDayRatesByCode: Map<String, Double> = historyPayload?.entries.orEmpty()
            .filter { entry ->
                entry.cup.isFinite() &&
                    entry.cup > 0.0 &&
                    HavanaTime.localDateFor(entry.timestamp.toInstant()) == prevDayDate
            }
            .associate { AlertCurrencies.normalizeCode(it.code) to it.cup }

        val detailsByCode = dto.details
            .mapNotNull { detail ->
                val code = detail.moneda?.let(AlertCurrencies::normalizeCode)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                code to detail
            }
            .toMap()

        val orderedCodes = buildList {
            for (detail in dto.details) {
                detail.moneda?.let(AlertCurrencies::normalizeCode)?.takeIf { it.isNotEmpty() }?.let(::add)
            }
            for (rawKey in dto.rates.keys) {
                val code = AlertCurrencies.normalizeCode(rawKey)
                if (code.isNotEmpty()) add(code)
            }
        }.distinct()

        val entries = mutableListOf<RateEntry>()
        for (code in orderedCodes) {
            val detail = detailsByCode[code]
            val value = dto.rates[code]
                ?: dto.rates.entries.firstOrNull { AlertCurrencies.normalizeCode(it.key) == code }?.value
                ?: detail?.valor
            if (value == null || !value.isFinite() || value <= 0.0) continue

            val prevDayValue = previousDayRatesByCode[code]
            val delta24h = if (prevDayValue != null && prevDayValue.isFinite() && prevDayValue > 0.0) {
                value - prevDayValue
            } else {
                null
            }
            val displayName = detail?.nombre?.trim()?.takeIf { it.isNotEmpty() }
                ?: HtmlExtractionUtils.DEFAULT_CURRENCY_NAMES[code]
                ?: code
            val tipo = detail?.tipo?.trim()?.takeIf { it.isNotEmpty() }
            val calculo = detail?.calculo?.trim()?.takeIf { it.isNotEmpty() }

            entries += RateEntry(
                code = code,
                name = displayName,
                cup = value,
                delta24h = delta24h,
                timestamp = publicationTs,
                source = DataSourceType.API.id,
                isApproximateTimestamp = isApproximate,
                tipo = tipo,
                calculo = calculo
            )
        }

        if (entries.isEmpty()) {
            throw ParseException("La respuesta no contiene tasas válidas")
        }

        return WebSnapshot(
            informal = entries,
            formal = emptyList(),
            source = DataSourceType.API,
            informalTimestamp = publicationTs,
            formalTimestamp = null,
            isInformalApproximate = isApproximate,
            isFormalApproximate = false,
            fetchedAt = fetchedAt,
            historicalInformal = historyPayload?.entries.orEmpty()
        )
    }

    private fun decodeRatesResponse(raw: String): TasasCupRatesResponse = try {
        json.decodeFromString(TasasCupRatesResponse.serializer(), raw)
    } catch (se: SerializationException) {
        throw ParseException("Respuesta de tasas inválida", se)
    }

    private suspend fun executeGetJson(
        url: String,
        forceRefresh: Boolean,
        allowErrorBodyFor503: Boolean = false
    ): String {
        var attempt = 0
        while (true) {
            val reply = workerTransport?.get(url, forceRefresh) ?: run {
                val request = Request.Builder().url(url)
                    .header("Accept", "application/json")
                    .header("User-Agent", MOBILE_USER_AGENT)
                    .apply { if (forceRefresh) cacheControl(CacheControl.FORCE_NETWORK) }
                    .build()
                okHttpClient.newCall(request).awaitResponse().use { response ->
                    WorkerHttpReply(response.code, response.header("Retry-After"),
                        readBoundedBody(response, MAX_JSON_RESPONSE_BYTES), response.protocol.toString())
                }
            }
            val code = reply.code
            val retryAfterSec = parseRetryAfterValue(reply.retryAfter)
            val bodyString = reply.body
            when {
                code in 200..299 -> {
                    if (bodyString.isBlank()) throw ParseException("Respuesta vacía del servidor")
                    return bodyString
                }
                code == 503 && allowErrorBodyFor503 && bodyString.isNotBlank() -> return bodyString
                code == 429 && attempt < MAX_429_RETRIES -> {
                    val waitSec = (retryAfterSec ?: DEFAULT_429_WAIT_SECONDS).coerceIn(1L, MAX_429_WAIT_SECONDS)
                    attempt++
                    delayMillis(waitSec * 1_000L)
                }
                workerTransport != null && code in listOf(502, 503, 504) && attempt == 0 -> {
                    attempt++
                    delayMillis(1_000L)
                }
                else -> throw WorkerApiException(
                    httpCode = code,
                    apiStatus = if (code == 503) ApiDataStatus.UNAVAILABLE else ApiDataStatus.UNKNOWN,
                    retryAfterSeconds = retryAfterSec,
                    message = when (code) {
                        400 -> "Solicitud inválida (HTTP 400)"
                        429 -> "Demasiadas solicitudes (HTTP 429)"
                        503 -> "Servicio temporalmente no disponible (HTTP 503)"
                        else -> "Error HTTP $code al consultar tasas"
                    }
                )
            }
        }
    }

    private fun resolvePublicationTimestamp(
        dto: TasasCupRatesResponse,
        fetchedAt: ZonedDateTime
    ): Pair<ZonedDateTime, Boolean> {
        val lastFetchInstant = parseIsoInstantMillis(dto.lastSuccessfulFetch)
            ?.let(Instant::ofEpochMilli)
        val maxAllowedInstant = fetchedAt.toInstant().plusSeconds(MAX_FUTURE_SKEW_SECONDS)
        val providerDate = parseLocalDate(dto.provider?.fecha)
        val providerTime = parseLocalTime(dto.provider?.hora)
        if (providerDate != null && providerTime != null) {
            if (lastFetchInstant != null && !lastFetchInstant.isAfter(maxAllowedInstant)) {
                val localDateTime = LocalDateTime.of(providerDate, providerTime)
                val asUtcMinus5 = localDateTime.toInstant(java.time.ZoneOffset.ofHours(-5))
                val asUtcMinus4 = localDateTime.toInstant(java.time.ZoneOffset.ofHours(-4))
                val matchesUtc5 = kotlin.math.abs(java.time.Duration.between(asUtcMinus5, lastFetchInstant).seconds) <= 300L
                val matchesUtc4 = kotlin.math.abs(java.time.Duration.between(asUtcMinus4, lastFetchInstant).seconds) <= 300L
                if (matchesUtc5 || matchesUtc4) {
                    return lastFetchInstant.atZone(HavanaTime.displayZoneFor(lastFetchInstant)) to false
                }
            }
            val instant = HavanaTime.localDateTimeToInstant(LocalDateTime.of(providerDate, providerTime))
            if (instant.isAfter(maxAllowedInstant)) {
                throw java.io.IOException("Future publication timestamp")
            }
            return instant.atZone(HavanaTime.displayZoneFor(instant)) to false
        }
        val windowHasta = dto.provider?.ventana?.hasta?.let(::parseSpaceDateTime)
        if (windowHasta != null) {
            if (windowHasta.toInstant().isAfter(maxAllowedInstant)) {
                throw java.io.IOException("Future publication timestamp")
            }
            return windowHasta.withZoneSameInstant(HavanaTime.displayZoneFor(windowHasta.toInstant())) to false
        }
        if (providerDate != null) {
            val dateInstant = HavanaTime.localDateTimeToInstant(providerDate.atTime(DAILY_SNAPSHOT_TIME))
            val dateTs = dateInstant.atZone(HavanaTime.displayZoneFor(dateInstant))
            if (dateInstant.isAfter(maxAllowedInstant)) throw java.io.IOException("Future publication date")
            return dateTs to true
        }
        if (lastFetchInstant != null && !lastFetchInstant.isAfter(maxAllowedInstant)) {
            return lastFetchInstant.atZone(HavanaTime.displayZoneFor(lastFetchInstant)) to true
        }
        return fetchedAt to true
    }

    private fun readBoundedBody(response: Response, maxBytes: Long): String {
        val body = response.body ?: return ""
        val declaredLength = body.contentLength()
        if (declaredLength > maxBytes) {
            throw IOException("Respuesta JSON excede el tamaño máximo permitido")
        }
        body.byteStream().use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0L
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw IOException("Respuesta JSON excede el tamaño máximo permitido")
                }
                out.write(buffer, 0, read)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }

    internal fun parseRetryAfterValue(rawHeader: String?, nowInstant: Instant = clockNow().toInstant()): Long? {
        val raw = rawHeader?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        raw.toLongOrNull()?.let { return it.takeIf { secs -> secs >= 0L } }
        return try {
            val retryInstant = ZonedDateTime.parse(raw, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
            java.time.Duration.between(nowInstant, retryInstant).seconds.coerceAtLeast(0L)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun parseLocalDate(raw: String?): LocalDate? {
        val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            LocalDate.parse(cleaned, DateTimeFormatter.ISO_LOCAL_DATE)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun parseLocalTime(raw: String?): LocalTime? {
        val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            LocalTime.parse(cleaned, DateTimeFormatter.ISO_LOCAL_TIME)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun parseSpaceDateTime(raw: String): ZonedDateTime? {
        val cleaned = raw.trim().takeIf { it.isNotEmpty() } ?: return null
        return try {
            val instant = HavanaTime.localDateTimeToInstant(LocalDateTime.parse(cleaned, SPACE_DATE_TIME_FORMATTER))
            instant.atZone(HavanaTime.displayZoneFor(instant))
        } catch (_: DateTimeParseException) {
            try {
                val instant = HavanaTime.localDateTimeToInstant(LocalDateTime.parse(cleaned, DateTimeFormatter.ISO_LOCAL_DATE_TIME))
                instant.atZone(HavanaTime.displayZoneFor(instant))
            } catch (_: DateTimeParseException) {
                null
            }
        }
    }

    private fun parseIsoInstantMillis(raw: String?): Long? {
        val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            Instant.parse(cleaned).toEpochMilli()
        } catch (_: DateTimeParseException) {
            null
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://tasascup-api.appmovilhabana.workers.dev"
        const val DEFAULT_HISTORY_DAYS = 90
        const val MAX_HISTORY_DAYS = 365
        const val DEFAULT_REFRESH_INTERVAL_SECONDS = 1200
        private const val MAX_429_RETRIES = 1
        private const val DEFAULT_429_WAIT_SECONDS = 2L
        private const val MAX_429_WAIT_SECONDS = 10L
        const val MAX_JSON_RESPONSE_BYTES: Long = 5L * 1024L * 1024L
        private const val MAX_FUTURE_SKEW_SECONDS: Long = 2L * 60L * 60L
        private val DAILY_SNAPSHOT_TIME: LocalTime = LocalTime.of(12, 0)
        private val SPACE_DATE_TIME_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        private val SUPPORTED_HISTORY_DAYS = listOf(7, 30, 90, 365)

        fun normalizeHistoryDays(requested: Int): Int =
            SUPPORTED_HISTORY_DAYS.firstOrNull { it >= requested } ?: MAX_HISTORY_DAYS
    }
}
