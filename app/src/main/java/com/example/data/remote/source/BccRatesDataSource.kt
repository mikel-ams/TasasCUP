package com.example.data.remote.source

import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.remote.parser.BccRatesParser
import com.example.util.HavanaTime
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.RatesDataSource
import com.example.domain.model.UserPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import com.example.domain.model.OfficialHistoryPoint
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BccRatesDataSource @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val preferencesStore: UserPreferencesStore
) : RatesDataSource {

    override val sourceType: DataSourceType = DataSourceType.BCC
    @Volatile private var lastHistoryFetchMillis: Long = 0L

    override suspend fun fetchLatest(forceRefresh: Boolean): FetchOutcome = withContext(Dispatchers.IO) {
        val prefs = preferencesStore.getPreferencesOnce()
        val nowHavana = ZonedDateTime.now(HavanaTime.ZONE_ID)

        // 1. Intentar API oficial del BCC (api.bc.gob.cu/v1/tasas-de-cambio/activas + histórico 30d)
        val apiOutcome = tryFetchFromApi(prefs, forceRefresh, nowHavana)
        if (apiOutcome != null) {
            return@withContext apiOutcome
        }

        // 2. Respaldo: página HTML oficial + widget iframe si existe
        fetchFromHtmlWithIframeFallback(prefs, forceRefresh, nowHavana)
    }

    private suspend fun tryFetchFromApi(
        prefs: UserPreferences,
        forceRefresh: Boolean,
        nowHavana: ZonedDateTime
    ): FetchOutcome? {
        return try {
            val request = buildRequest(
                url = URL_BCC_API_ACTIVE,
                accept = "application/json, text/plain, */*",
                prefs = prefs,
                forceRefresh = forceRefresh
            )
            okHttpClient.newCall(request).awaitResponse().use { response ->
                if (response.code == 304) {
                    return FetchOutcome.NotModified
                }
                if (!response.isSuccessful) {
                    return null
                }
                val body = readBodyBounded(response).takeIf { it.isNotBlank() } ?: return null
                val etag = response.header("ETag")
                val lastModified = response.header("Last-Modified")
                val nowMs = nowHavana.toInstant().toEpochMilli()
                val shouldFetchHistory = lastHistoryFetchMillis == 0L ||
                    (nowMs - lastHistoryFetchMillis) >= HISTORY_COOLDOWN_MILLIS
                val historyPoints = if (shouldFetchHistory) {
                    val fetched = fetchApiHistoryMultiCurrencySafely(nowHavana)
                    if (fetched.isNotEmpty()) lastHistoryFetchMillis = nowMs
                    fetched
                } else {
                    emptyList()
                }
                val snapshot = BccRatesParser.parseJson(
                    jsonRaw = body,
                    fetchedAt = nowHavana,
                    extraHistoryPoints = historyPoints
                )
                FetchOutcome.Success(
                    snapshot = snapshot,
                    etag = etag,
                    lastModified = lastModified
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    private suspend fun fetchApiHistoryMultiCurrencySafely(
        nowHavana: ZonedDateTime
    ): List<OfficialHistoryPoint> = coroutineScope {
        val today = nowHavana.toLocalDate()
        val start = today.minusDays(30).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val end = today.format(DateTimeFormatter.ISO_LOCAL_DATE)

        val permits = Semaphore(2)
        HISTORY_CURRENCIES.map { currencyCode ->
            async { permits.withPermit {
                try {
                    val url = "$URL_BCC_API_HISTORY?fechaInicio=$start&fechaFin=$end&codigoMoneda=$currencyCode"
                    val request = Request.Builder()
                        .url(url)
                        .header("User-Agent", MOBILE_USER_AGENT)
                        .header("Accept", "application/json, */*")
                        .header("Accept-Language", "es-CU,es;q=0.9,en;q=0.5")
                        .build()
                    okHttpClient.newCall(request).awaitResponse().use { response ->
                        if (!response.isSuccessful) return@use emptyList()
                        val raw = readBodyBounded(response).takeIf { it.isNotBlank() } ?: return@use emptyList()
                        BccRatesParser.parseHistoryJson(
                            jsonRaw = raw,
                            referenceTs = nowHavana,
                            currencyHint = currencyCode
                        )
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    emptyList()
                }
            } }
        }.awaitAll().flatten()
    }

    private suspend fun fetchFromHtmlWithIframeFallback(
        prefs: UserPreferences,
        forceRefresh: Boolean,
        nowHavana: ZonedDateTime
    ): FetchOutcome {
        val request = buildRequest(
            url = URL_BCC_RATES,
            accept = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            prefs = prefs,
            forceRefresh = true,
            includeConditionalHeaders = false
        )

        return okHttpClient.newCall(request).awaitResponse().use { response ->
            if (response.code == 304) {
                return@use FetchOutcome.NotModified
            }
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} desde bc.gob.cu")
            }
            val html = readBodyBounded(response).takeIf { it.isNotBlank() }
                ?: throw IOException("Respuesta vacía desde bc.gob.cu")
            val etag = response.header("ETag")
            val lastModified = response.header("Last-Modified")

            val parsedDirect = try {
                BccRatesParser.parse(html = html, fetchedAt = nowHavana)
            } catch (ce: CancellationException) {
                throw ce
            } catch (directError: Throwable) {
                val iframeUrl = BccRatesParser.extractWidgetIframeUrl(html) ?: URL_BCC_WIDGET
                val iframeHtml = fetchSimpleText(iframeUrl) ?: throw directError
                BccRatesParser.parse(html = iframeHtml, fetchedAt = nowHavana)
            }

            FetchOutcome.Success(
                snapshot = parsedDirect,
                etag = null,
                lastModified = null
            )
        }
    }

    private suspend fun fetchSimpleText(url: String): String? {
        if (!BccRatesParser.isAllowedBccHttpsUrl(url)) return null
        val noRedirectClient = okHttpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        return try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", MOBILE_USER_AGENT)
                .header("Accept", "text/html,application/json,*/*")
                .build()
            noRedirectClient.newCall(req).awaitResponse().use { resp ->
                if (resp.isSuccessful) readBodyBounded(resp).takeIf { it.isNotBlank() } else null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    private fun buildRequest(
        url: String,
        accept: String,
        prefs: UserPreferences,
        forceRefresh: Boolean,
        includeConditionalHeaders: Boolean = true
    ): Request {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", MOBILE_USER_AGENT)
            .header("Accept", accept)
            .header("Accept-Language", "es-CU,es;q=0.9,en;q=0.5")

        if (forceRefresh || !includeConditionalHeaders) {
            if (forceRefresh) {
                builder.cacheControl(CacheControl.FORCE_NETWORK)
            }
        } else {
            prefs.bccEtag?.takeIf { it.isNotBlank() }?.let {
                builder.header("If-None-Match", it)
            }
            prefs.bccLastModified?.takeIf { it.isNotBlank() }?.let {
                builder.header("If-Modified-Since", it)
            }
        }
        return builder.build()
    }

    companion object {
        const val URL_BCC_RATES = "https://www.bc.gob.cu/tasas-de-cambio"
        const val URL_BCC_WIDGET = "https://www.bc.gob.cu/widget/tasas-de-cambio"
        const val URL_BCC_API_ACTIVE = "https://api.bc.gob.cu/v1/tasas-de-cambio/activas"
        const val URL_BCC_API_HISTORY = "https://api.bc.gob.cu/v1/tasas-de-cambio/historico"
        private const val HISTORY_COOLDOWN_MILLIS = 6L * 60L * 60L * 1_000L
        private val HISTORY_CURRENCIES = listOf("USD", "EUR", "CAD", "GBP", "MXN", "CHF", "RUB")
    }
}
