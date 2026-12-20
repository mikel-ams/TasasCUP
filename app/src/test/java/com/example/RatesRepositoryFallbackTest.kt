package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.TasasDatabase
import com.example.data.remote.source.TasasCupApiDataSource
import com.example.data.repository.RatesRepository
import com.example.data.repository.SyncResult
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.ApiDataStatus
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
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
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RatesRepositoryFallbackTest {

    private lateinit var database: TasasDatabase
    private lateinit var context: Context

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
    fun `falls back silently to cubadivisas when worker api returns 503`() = runTest {
        val interceptor = Interceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(503)
                .message("Service Unavailable")
                .body("""{"success":false,"status":"unavailable","lastError":"upstream_down"}"""
                    .toResponseBody("application/json".toMediaType()))
                .build()
        }

        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val harness = createTestPrefsHarness(context, backgroundScope, "fallback_503")
        val prefsStore = harness.preferencesStore
        prefsStore.setIncludeBccOfficial(false)
        val json = Json { ignoreUnknownKeys = true }

        val cubaFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) {
            FetchOutcome.Success(
                snapshot = sampleSnapshot(
                    source = DataSourceType.CUBADIVISAS,
                    usdCup = 970.00,
                    formalRates = emptyList()
                )
            )
        }
        var widgetUpdates = 0
        val widgetUpdater = object : WidgetUpdater {
            override suspend fun updateAllWidgets() {
                widgetUpdates++
            }
        }

        val repository = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = prefsStore,
            apiDataSource = TasasCupApiDataSource(client, json),
            cubaDivisasFallback = cubaFallback,
            bccDataSource = null,
            widgetUpdater = widgetUpdater
        )

        val result = repository.syncRates(forceRefresh = true)
        assertTrue(result is SyncResult.Updated)
        val updated = result as SyncResult.Updated
        assertEquals(DataSourceType.CUBADIVISAS, updated.source)
        assertTrue(updated.usedFallback)
        assertEquals(ApiDataStatus.DEGRADED, updated.apiStatus)
        assertEquals(1, cubaFallback.calls)
        assertEquals(1, widgetUpdates)

        val stored = repository.observeLatestRates().first()
        assertNotNull(stored)
        assertEquals(DataSourceType.CUBADIVISAS, stored?.informalSource)
        assertTrue(stored?.isDegraded == true)
        assertEquals(970.00, stored?.informal?.first { it.code == "USD" }?.cup ?: 0.0, 0.001)
    }

    @Test
    fun `falls back silently to cubadivisas on network io error`() = runTest {
        val interceptor = Interceptor {
            throw IOException("Network timeout")
        }

        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val harness = createTestPrefsHarness(context, backgroundScope, "fallback_io")
        val prefsStore = harness.preferencesStore
        prefsStore.setIncludeBccOfficial(false)
        val json = Json { ignoreUnknownKeys = true }

        val cubaFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) {
            FetchOutcome.Success(
                snapshot = sampleSnapshot(
                    source = DataSourceType.CUBADIVISAS,
                    usdCup = 965.00,
                    formalRates = emptyList()
                )
            )
        }
        var widgetUpdates = 0
        val widgetUpdater = object : WidgetUpdater {
            override suspend fun updateAllWidgets() {
                widgetUpdates++
            }
        }

        val repository = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = prefsStore,
            apiDataSource = TasasCupApiDataSource(client, json),
            cubaDivisasFallback = cubaFallback,
            bccDataSource = null,
            widgetUpdater = widgetUpdater
        )

        val result = repository.syncRates(forceRefresh = true)
        assertTrue(result is SyncResult.Updated)
        val updated = result as SyncResult.Updated
        assertEquals(DataSourceType.CUBADIVISAS, updated.source)
        assertTrue(updated.usedFallback)
        assertEquals(1, widgetUpdates)

        val stored = repository.observeLatestRates().first()
        assertEquals(965.00, stored?.informal?.first { it.code == "USD" }?.cup ?: 0.0, 0.001)
    }
}
