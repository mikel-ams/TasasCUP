package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.TasasDatabase
import com.example.data.remote.source.WorkerHistoryPayload
import com.example.data.repository.RatesRepository
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.ApiDataStatus
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.RateEntry
import com.example.util.HavanaTime
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoomMigrationAndConcurrencyTest {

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
    fun `concurrent syncRates and syncHistoryForRange do not create duplicate history points`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "concurrency_dedup")
        harness.preferencesStore.setIncludeBccOfficial(false)
        val refNow = ZonedDateTime.of(2026, 12, 20, 10, 0, 0, 0, HavanaTime.ZONE_ID)
        val historyEntries = (1..5).map { daysAgo ->
            RateEntry(
                code = "USD",
                name = "Dólar Estadounidense",
                cup = 360.0 + daysAgo,
                delta24h = 1.0,
                timestamp = refNow.minusDays(daysAgo.toLong()),
                source = DataSourceType.API.id,
                isApproximateTimestamp = true
            )
        }
        val historyPayload = WorkerHistoryPayload(
            entries = historyEntries,
            requestedDays = 90,
            availableDays = 5,
            lastDailySnapshotDate = refNow.toLocalDate(),
            status = ApiDataStatus.OK,
            stale = false
        )
        val apiSource = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                sampleWorkerResult(
                    snapshot = sampleSnapshot(
                        usdCup = 370.0,
                        timestamp = refNow,
                        formalRates = emptyList()
                    ).copy(historicalInformal = historyEntries),
                    historyPayload = historyPayload
                )
            },
            historyHandler = { _, _ -> historyPayload }
        )

        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = apiSource,
            cubaDivisasFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { FetchOutcome.NotModified },
            bccDataSource = null,
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit },
            clockMillis = { refNow.toInstant().toEpochMilli() }
        )

        val jobs = listOf(
            async { repo.syncRates(forceRefresh = true) },
            async { repo.syncHistoryForRange(90) },
            async { repo.syncHistoryForRange(90) }
        )
        jobs.awaitAll()

        val usdHistory = repo.observeHistoryForCurrency("USD").first()
        val distinctDays = usdHistory
            .map { java.time.Instant.ofEpochMilli(it.timestampEpochMillis).atZone(HavanaTime.ZONE_ID).toLocalDate() }
            .distinct()
        assertEquals("No duplicate rows per day across concurrent sync/history jobs", distinctDays.size, usdHistory.size)
        assertTrue(usdHistory.size >= 5)
    }

    @Test
    fun `manual forceRefresh does not re-download 90d history while within cooldown and local history exists`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "history_cooldown")
        harness.preferencesStore.setIncludeBccOfficial(false)
        var nowMillis = ZonedDateTime.of(2026, 12, 20, 12, 0, 0, 0, HavanaTime.ZONE_ID).toInstant().toEpochMilli()
        val includeHistoryCalls = mutableListOf<Boolean>()
        val refNow = ZonedDateTime.of(2026, 12, 20, 12, 0, 0, 0, HavanaTime.ZONE_ID)
        val historyEntries = listOf(
            RateEntry("USD", "Dólar", 358.0, null, refNow.minusDays(2), "api"),
            RateEntry("USD", "Dólar", 359.0, 1.0, refNow.minusDays(1), "api")
        )
        val apiSource = FakeTasasCupApiDataSource(
            ratesHandler = { includeHistory, _, _ ->
                includeHistoryCalls += includeHistory
                sampleWorkerResult(
                    snapshot = sampleSnapshot(
                        usdCup = 360.0,
                        timestamp = refNow,
                        formalRates = emptyList()
                    ).copy(historicalInformal = if (includeHistory) historyEntries else emptyList()),
                    historyPayload = if (includeHistory) {
                        WorkerHistoryPayload(historyEntries, 90, 2, refNow.toLocalDate(), ApiDataStatus.OK, false)
                    } else {
                        null
                    },
                    lastSuccessfulFetchMillis = nowMillis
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
            clockMillis = { nowMillis }
        )

        repo.syncRates(forceRefresh = true)
        nowMillis += 60_000L
        repo.syncRates(forceRefresh = true)

        assertEquals(listOf(true, false), includeHistoryCalls)
    }
}
