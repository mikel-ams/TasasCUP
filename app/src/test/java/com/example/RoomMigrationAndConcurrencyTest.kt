package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.TasasDatabase
import com.example.data.local.db.RateSnapshotEntity
import com.example.data.local.db.RateEntryEntity
import com.example.ui.viewmodel.coveredHistoryDays
import com.example.data.remote.source.WorkerHistoryPayload
import com.example.data.repository.RatesRepository
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.ApiDataStatus
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.RateEntry
import com.example.util.HavanaTime
import kotlinx.coroutines.CompletableDeferred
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
    fun `history projection ignores inferior source without deleting raw observations and counts per currency`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "history_projection")
        val dao = database.tasasDao()
        val now = ZonedDateTime.of(2026, 12, 20, 12, 0, 0, 0, HavanaTime.ZONE_ID)
        suspend fun insert(code: String, value: Double, date: ZonedDateTime, source: DataSourceType) {
            val ms = date.toInstant().toEpochMilli()
            dao.insertFullSnapshot(
                RateSnapshotEntity(source = source.id, fetchedAtEpochMillis = ms,
                    informalTimestampEpochMillis = ms, formalTimestampEpochMillis = null,
                    isInformalApproximate = false, isFormalApproximate = false),
                listOf(RateEntryEntity(snapshotId = 0, code = code, name = code, cup = value,
                    delta24h = null, timestampEpochMillis = ms, source = source.id, isApproximateTimestamp = false)),
                emptyList()
            )
        }
        insert("USD", 999.0, now.minusDays(1), DataSourceType.CUBADIVISAS)
        insert("USD", 370.0, now.minusDays(1), DataSourceType.API)
        insert("USD", 371.0, now.minusDays(1).plusHours(1), DataSourceType.API)
        insert("USD", 380.0, now, DataSourceType.API)
        insert("EUR", 400.0, now, DataSourceType.API)
        val repo = RatesRepository(
            dao = dao, preferencesStore = harness.preferencesStore,
            apiDataSource = FakeTasasCupApiDataSource(ratesHandler = { _, _, _ -> error("unused") }),
            cubaDivisasFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { FetchOutcome.NotModified },
            bccDataSource = null, widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit },
            clockMillis = { now.toInstant().toEpochMilli() }
        )
        val usd = repo.observeHistoryForCurrency("USD").first()
        assertEquals(listOf(370.0, 371.0, 380.0), usd.map { it.cup })
        assertEquals(4, dao.observeHistoryForCurrency("USD").first().size)
        val multi = repo.observeMultiCurrencyHistory(listOf("USD", "EUR")).first()
        val start = now.minusDays(2).toInstant().toEpochMilli()
        val end = now.toInstant().toEpochMilli()
        assertEquals(2, coveredHistoryDays(multi.getValue("USD"), start, end))
        assertEquals(1, coveredHistoryDays(multi.getValue("EUR"), start, end))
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
                    snapshot = sampleSnapshot(usdCup = 360.0, timestamp = refNow, formalRates = emptyList()),
                    lastSuccessfulFetchMillis = nowMillis
                )
            },
            historyHandler = { days, _ ->
                WorkerHistoryPayload(historyEntries, days, 2, refNow.toLocalDate(), ApiDataStatus.OK, false)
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

        assertEquals(listOf(false, false), includeHistoryCalls)
        assertEquals(1, apiSource.historyCalls)
        assertEquals(3, repo.observeHistoryForCurrency("USD").first().size)
    }

    @Test
    fun `current rates are persisted before a slow history response completes`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "history_gate")
        harness.preferencesStore.setIncludeBccOfficial(false)
        val now = ZonedDateTime.of(2026, 12, 20, 12, 0, 0, 0, HavanaTime.ZONE_ID)
        val entered = CompletableDeferred<Unit>()
        val releaseHistory = CompletableDeferred<Unit>()
        val api = FakeTasasCupApiDataSource(
            ratesHandler = { includeHistory, _, _ ->
                assertTrue(!includeHistory)
                sampleWorkerResult(snapshot = sampleSnapshot(timestamp = now, formalRates = emptyList()))
            },
            historyHandler = { days, _ ->
                entered.complete(Unit)
                releaseHistory.await()
                WorkerHistoryPayload(emptyList(), days, 0, null, ApiDataStatus.OK, false)
            }
        )
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = api,
            cubaDivisasFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { FetchOutcome.NotModified },
            bccDataSource = null,
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit },
            clockMillis = { now.toInstant().toEpochMilli() }
        )
        val sync = async { repo.syncRates(forceRefresh = true) }
        try {
            entered.await()
            assertEquals(360.0, repo.observeLatestRates().first()!!.informal.first { it.code == "USD" }.cup, 0.001)
            assertTrue(!sync.isCompleted)
        } finally {
            releaseHistory.complete(Unit)
        }
        assertTrue(sync.await() is com.example.data.repository.SyncResult.Updated)
    }

}
