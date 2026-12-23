package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.TasasDatabase
import com.example.data.remote.source.TasasCupApiDataSource
import com.example.data.repository.RatesFreshnessPolicy
import com.example.data.repository.RatesRepository
import com.example.data.repository.SyncResult
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.ApiDataStatus
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.util.HavanaTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RatesFreshnessAndProvenanceTest {

    private lateinit var context: Context
    private lateinit var database: TasasDatabase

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
    fun `rejected fallback reports failure with fresh cached rates and keeps its last success`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "rejected_fallback")
        harness.preferencesStore.setIncludeBccOfficial(false)
        val now = ZonedDateTime.of(2026, 12, 20, 12, 0, 0, 0, HavanaTime.ZONE_ID)
        var fail = false
        val api = FakeTasasCupApiDataSource(ratesHandler = { _, _, _ ->
            if (fail) throw IOException("API down")
            sampleWorkerResult(snapshot = sampleSnapshot(timestamp = now, usdCup = 380.0, formalRates = emptyList()))
        })
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = api,
            cubaDivisasFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) {
                FetchOutcome.Success(snapshot = sampleSnapshot(DataSourceType.CUBADIVISAS,
                    now.minusHours(1), usdCup = 365.0, formalRates = emptyList()))
            },
            bccDataSource = null,
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit },
            clockMillis = { now.toInstant().toEpochMilli() }
        )
        assertTrue(repo.syncRates(true) is SyncResult.Updated)
        val success = harness.preferencesStore.getPreferencesOnce().workerLastSuccessfulFetchMillis
        fail = true
        val result = repo.syncRates(true) as SyncResult.Failure
        assertTrue(result.hasCachedData)
        val bundle = repo.observeLatestRates().first()!!
        assertEquals(380.0, bundle.informal.first { it.code == "USD" }.cup, 0.001)
        assertEquals(ApiDataStatus.DEGRADED, bundle.apiStatus)
        assertFalse(bundle.isStale)
        assertEquals(success, harness.preferencesStore.getPreferencesOnce().workerLastSuccessfulFetchMillis)
    }

    @Test
    fun `cubadivisas fallback computes real stale flag from publication age instead of hardcoding false`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "cd_stale_age")
        harness.preferencesStore.setIncludeBccOfficial(false)
        val now = ZonedDateTime.of(2026, 12, 20, 14, 0, 0, 0, HavanaTime.ZONE_ID)
        val oldPub = now.minusHours(18)

        val apiSource = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ -> throw IOException("API down") }
        )
        val cubaFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) {
            FetchOutcome.Success(
                snapshot = sampleSnapshot(
                    source = DataSourceType.CUBADIVISAS,
                    timestamp = oldPub,
                    usdCup = 372.0,
                    formalRates = emptyList()
                )
            )
        }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = apiSource,
            cubaDivisasFallback = cubaFallback,
            bccDataSource = null,
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit },
            clockMillis = { now.toInstant().toEpochMilli() }
        )

        val result = repo.syncRates(forceRefresh = true)
        assertTrue(result is SyncResult.Updated)
        val updated = result as SyncResult.Updated
        assertEquals(ApiDataStatus.DEGRADED, updated.apiStatus)
        assertTrue("18h old CubaDivisas fallback must be flagged stale", updated.isStale)
        assertTrue(repo.observeLatestRates().first()!!.isStale)
    }

    @Test
    fun `older snapshot does not overwrite newer stored informal rates`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "no_older_overwrite")
        harness.preferencesStore.setIncludeBccOfficial(false)
        val newerTs = ZonedDateTime.of(2026, 12, 20, 12, 0, 0, 0, HavanaTime.ZONE_ID)
        val olderTs = newerTs.minusHours(4)
        var step = 0

        val apiSource = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                step++
                val ts = if (step == 1) newerTs else olderTs
                val cup = if (step == 1) 380.0 else 365.0
                sampleWorkerResult(
                    snapshot = sampleSnapshot(usdCup = cup, timestamp = ts, formalRates = emptyList())
                )
            }
        )
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = apiSource,
            cubaDivisasFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { FetchOutcome.NotModified },
            bccDataSource = null,
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit },
            clockMillis = { newerTs.toInstant().toEpochMilli() }
        )

        assertTrue(repo.syncRates(forceRefresh = true) is SyncResult.Updated)
        val second = repo.syncRates(forceRefresh = true)
        assertEquals(SyncResult.UpToDate, second)
        assertEquals(380.0, repo.observeLatestRates().first()!!.informal.first { it.code == "USD" }.cup, 0.001)
    }

    @Test
    fun `future publication timestamp is sanitized to fetch time and marked approximate`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "future_ts_sanitized")
        harness.preferencesStore.setIncludeBccOfficial(false)
        val now = ZonedDateTime.of(2026, 12, 20, 12, 0, 0, 0, HavanaTime.ZONE_ID)
        val futureTs = now.plusDays(2)

        val apiSource = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                sampleWorkerResult(
                    snapshot = sampleSnapshot(usdCup = 375.0, timestamp = futureTs, formalRates = emptyList())
                )
            }
        )
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = apiSource,
            cubaDivisasFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { FetchOutcome.NotModified },
            bccDataSource = null,
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit },
            clockMillis = { now.toInstant().toEpochMilli() }
        )

        repo.syncRates(forceRefresh = true)
        val latest = repo.observeLatestRates().first()!!
        assertTrue(latest.isInformalApproximate)
        assertTrue(latest.isStale)
        assertEquals(now.toInstant().toEpochMilli(), latest.informalTimestamp!!.toInstant().toEpochMilli())
    }

    @Test
    fun `TasasCupApiDataSource parses Retry-After as seconds and RFC-1123 HTTP-date`() {
        val nowInstant = Instant.parse("2026-12-20T15:00:00Z")
        val dataSource = TasasCupApiDataSource(
            okHttpClient = OkHttpClient(),
            json = Json { ignoreUnknownKeys = true },
            clockNow = { nowInstant.atZone(HavanaTime.ZONE_ID) }
        )
        assertEquals(42L, dataSource.parseRetryAfterValue("42", nowInstant))
        val httpDate = DateTimeFormatter.RFC_1123_DATE_TIME.format(nowInstant.plusSeconds(120).atZone(ZoneOffset.UTC))
        assertEquals(120L, dataSource.parseRetryAfterValue(httpDate, nowInstant))
        assertEquals(null, dataSource.parseRetryAfterValue("not-a-date", nowInstant))
    }

    @Test
    fun `HavanaTime applies temporary UTC-4 offset only during Nov 2026 to Mar 2027 window`() {
        val insideWindow = Instant.parse("2026-12-20T16:00:00Z")
        val afterWindow = Instant.parse("2027-04-01T16:00:00Z")
        assertEquals(12, insideWindow.atZone(HavanaTime.displayZoneFor(insideWindow)).hour)
        assertEquals(HavanaTime.ZONE_ID, HavanaTime.displayZoneFor(afterWindow))

        val nowMs = insideWindow.toEpochMilli()
        assertFalse(RatesFreshnessPolicy.isFreshForAlerts(nowMs - 25L * 3600_000L, nowMs, isStale = false))
        assertTrue(RatesFreshnessPolicy.isFreshForAlerts(nowMs - 2L * 3600_000L, nowMs, isStale = false))
    }
}
