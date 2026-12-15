package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.TasasDatabase
import com.example.data.remote.source.ElToqueApiDataSource
import com.example.data.remote.source.TelegramScraperDataSource
import com.example.data.remote.source.WebScraperDataSource
import com.example.data.repository.RatesRepository
import com.example.data.repository.SyncResult
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.DataSourceType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RatesRepositoryFallbackTest {

    private lateinit var database: TasasDatabase
    private lateinit var context: Context

    private fun readResource(name: String): String =
        requireNotNull(javaClass.classLoader?.getResourceAsStream(name)) {
            "Missing test resource: $name"
        }.bufferedReader().use { it.readText() }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, TasasDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun `falls back to telegram when web html lacks informal table`() = runTest {
        val noTableHtml = readResource("eltoque_no_table.html")
        val telegramHtml = readResource("telegram_sample.html")

        val interceptor = Interceptor { chain ->
            val url = chain.request().url.toString()
            val body = if (url.contains("t.me")) telegramHtml else noTableHtml
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody("text/html".toMediaType()))
                .build()
        }

        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val harness = createTestPrefsHarness(context, backgroundScope, "fallback")
        val prefsStore = harness.preferencesStore
        val json = Json { ignoreUnknownKeys = true }
        var widgetUpdates = 0
        val widgetUpdater = object : WidgetUpdater {
            override suspend fun updateAllWidgets() {
                widgetUpdates++
            }
        }

        val repository = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = prefsStore,
            webDataSource = WebScraperDataSource(client, prefsStore),
            telegramDataSource = TelegramScraperDataSource(client),
            apiDataSource = ElToqueApiDataSource(client, prefsStore, json),
            widgetUpdater = widgetUpdater
        )

        val result = repository.syncRates(forceRefresh = true)
        assertTrue(result is SyncResult.Updated)
        val updated = result as SyncResult.Updated
        assertEquals(DataSourceType.TELEGRAM, updated.source)
        assertTrue(updated.usedFallback)
        assertEquals(1, widgetUpdates)

        val stored = repository.observeLatestRates().first()
        assertNotNull(stored)
        assertEquals(DataSourceType.TELEGRAM, stored?.informalSource)
        assertEquals(970.00, stored?.informal?.first { it.code == "USD" }?.cup ?: 0.0, 0.001)
    }
}
