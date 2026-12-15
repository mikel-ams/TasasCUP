package com.example.data.remote.source

import com.example.data.remote.parser.ElToqueTelegramParser
import com.example.data.remote.parser.ElToqueWebParser
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.RatesDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TelegramScraperDataSource @Inject constructor(
    private val okHttpClient: OkHttpClient
) : RatesDataSource {

    override val sourceType: DataSourceType = DataSourceType.TELEGRAM

    override suspend fun fetchLatest(forceRefresh: Boolean): FetchOutcome = withContext(Dispatchers.IO) {
        val requestBuilder = Request.Builder()
            .url(URL_TELEGRAM_CHANNEL)
            .header("User-Agent", WebScraperDataSource.MOBILE_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "es-CU,es;q=0.9,en;q=0.5")
        if (forceRefresh) {
            requestBuilder.cacheControl(okhttp3.CacheControl.FORCE_NETWORK)
        }

        okHttpClient.newCall(requestBuilder.build()).awaitResponse().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} desde Telegram")
            }
            val html = response.body?.string()
                ?: throw IOException("Respuesta vacía desde Telegram")
            val snapshot = ElToqueTelegramParser.parseHtml(
                html = html,
                fetchedAt = ZonedDateTime.now(ElToqueWebParser.HAVANA)
            )
            FetchOutcome.Success(snapshot = snapshot)
        }
    }

    companion object {
        const val URL_TELEGRAM_CHANNEL = "https://t.me/s/eltoque_oficial"
    }
}
