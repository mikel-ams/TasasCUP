package com.example.data.remote.source

import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.remote.parser.ElToqueWebParser
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.RatesDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WebScraperDataSource @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val preferencesStore: UserPreferencesStore
) : RatesDataSource {

    override val sourceType: DataSourceType = DataSourceType.WEB

    override suspend fun fetchLatest(forceRefresh: Boolean): FetchOutcome = withContext(Dispatchers.IO) {
        val prefs = preferencesStore.getPreferencesOnce()
        val requestBuilder = Request.Builder()
            .url(URL_ELTOQUE_RATES)
            .header("User-Agent", MOBILE_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "es-CU,es;q=0.9,en;q=0.5")

        if (forceRefresh) {
            requestBuilder.cacheControl(CacheControl.FORCE_NETWORK)
        } else {
            prefs.webEtag?.takeIf { it.isNotBlank() }?.let {
                requestBuilder.header("If-None-Match", it)
            }
            prefs.webLastModified?.takeIf { it.isNotBlank() }?.let {
                requestBuilder.header("If-Modified-Since", it)
            }
        }

        okHttpClient.newCall(requestBuilder.build()).awaitResponse().use { response ->
            if (response.code == 304) {
                return@withContext FetchOutcome.NotModified
            }
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} desde eltoque.com")
            }
            val html = response.body?.string()
                ?: throw IOException("Respuesta vacía desde eltoque.com")
            val etag = response.header("ETag")
            val lastModified = response.header("Last-Modified")
            val snapshot = ElToqueWebParser.parse(
                html = html,
                fetchedAt = ZonedDateTime.now(ElToqueWebParser.HAVANA)
            )
            // Los validadores ETag / Last-Modified se devuelven al repositorio para persistirlos
            // únicamente después de que Room haya guardado correctamente el snapshot.
            FetchOutcome.Success(
                snapshot = snapshot,
                etag = etag,
                lastModified = lastModified
            )
        }
    }

    companion object {
        const val URL_ELTOQUE_RATES = "https://eltoque.com/tasas-de-cambio-cuba"
        const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
