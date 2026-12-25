package com.example.data.remote.source

import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.remote.parser.CubaDivisasParser
import com.example.util.HavanaTime
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.RatesDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CubaDivisasDataSource @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val preferencesStore: UserPreferencesStore
) : RatesDataSource {

    override val sourceType: DataSourceType = DataSourceType.CUBADIVISAS

    override suspend fun fetchLatest(forceRefresh: Boolean): FetchOutcome = withContext(Dispatchers.IO) {
        val prefs = preferencesStore.getPreferencesOnce()
        val requestBuilder = Request.Builder()
            .url(URL_CUBADIVISAS)
            .header("User-Agent", MOBILE_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "es-CU,es;q=0.9,en;q=0.5")

        if (forceRefresh) {
            requestBuilder.cacheControl(CacheControl.FORCE_NETWORK)
        } else {
            prefs.cubaDivisasEtag?.takeIf { it.isNotBlank() }?.let {
                requestBuilder.header("If-None-Match", it)
            }
            prefs.cubaDivisasLastModified?.takeIf { it.isNotBlank() }?.let {
                requestBuilder.header("If-Modified-Since", it)
            }
        }

        okHttpClient.newCall(requestBuilder.build()).awaitResponse().use { response ->
            if (response.code == 304) {
                return@withContext FetchOutcome.NotModified
            }
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} desde cubadivisas.com")
            }
            val html = readBodyBounded(response).takeIf { it.isNotBlank() }
                ?: throw IOException("Respuesta vacía desde cubadivisas.com")
            val etag = response.header("ETag")
            val lastModified = response.header("Last-Modified")
            val snapshot = CubaDivisasParser.parse(
                html = html,
                fetchedAt = Instant.now().let { it.atZone(HavanaTime.displayZoneFor(it)) }
            )
            FetchOutcome.Success(
                snapshot = snapshot,
                etag = etag,
                lastModified = lastModified
            )
        }
    }

    companion object {
        const val URL_CUBADIVISAS = "https://cubadivisas.com"
    }
}
