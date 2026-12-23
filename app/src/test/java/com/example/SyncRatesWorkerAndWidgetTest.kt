package com.example

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import com.example.data.local.db.TasasDatabase
import com.example.data.repository.RatesRepository
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.ui.viewmodel.HomeViewModel
import com.example.util.Formatters
import com.example.util.HavanaTime
import com.example.widget.WidgetLayoutBucket
import com.example.widget.WidgetUiData
import com.example.widget.buildOrderedRates
import com.example.widget.computeWidgetTypeScale
import com.example.widget.formatWidgetCupValue
import com.example.widget.selectWidgetLayoutBucket
import com.example.widget.selectWidgetTimestamp
import com.example.widget.selectWidgetVisibleSecondaryRows
import com.example.widget.shouldShowWidgetTrend
import com.example.worker.SyncRatesWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
import java.time.ZoneOffset
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SyncRatesWorkerAndWidgetTest {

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
    fun `worker retries before max attempts and returns failure once exhausted`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "worker_retry")
        harness.preferencesStore.setIncludeBccOfficial(false)
        val failingApi = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ -> throw IOException("Network unreachable") }
        )
        val failingFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) {
            throw IOException("Fallback unreachable")
        }
        var widgetUpdates = 0
        val updater = object : WidgetUpdater {
            override suspend fun updateAllWidgets() {
                widgetUpdates++
            }
        }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = failingApi,
            cubaDivisasFallback = failingFallback,
            bccDataSource = null,
            widgetUpdater = updater
        )

        harness.preferencesStore.setWidgetLoading(true)
        val attempt0 = SyncRatesWorker.runSyncWork(
            ratesRepository = repo,
            preferencesStore = harness.preferencesStore,
            widgetUpdater = updater,
            forceRefresh = true,
            runAttemptCount = 0,
            widgetRefresh = true
        )
        assertEquals(ListenableWorker.Result.retry(), attempt0)
        assertFalse(harness.preferencesStore.isWidgetLoadingFlow.first())

        val attempt1 = SyncRatesWorker.runSyncWork(
            ratesRepository = repo,
            preferencesStore = harness.preferencesStore,
            widgetUpdater = updater,
            forceRefresh = false,
            runAttemptCount = 1
        )
        assertEquals(ListenableWorker.Result.retry(), attempt1)

        harness.preferencesStore.setWidgetLoading(true)
        val attemptExhausted = SyncRatesWorker.runSyncWork(
            ratesRepository = repo,
            preferencesStore = harness.preferencesStore,
            widgetUpdater = updater,
            forceRefresh = true,
            runAttemptCount = SyncRatesWorker.MAX_RETRY_ATTEMPTS,
            widgetRefresh = true
        )
        assertEquals(ListenableWorker.Result.failure(), attemptExhausted)
        assertFalse(harness.preferencesStore.isWidgetLoadingFlow.first())
        assertTrue(widgetUpdates >= 3)
    }

    @Test
    fun `widget worker owns loading and periodic worker cannot clear it`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "widget_owner")
        harness.preferencesStore.setIncludeBccOfficial(false)
        var cancel = false
        val api = FakeTasasCupApiDataSource(ratesHandler = { _, _, _ ->
            if (cancel) throw CancellationException("cancel")
            sampleWorkerResult()
        })
        val updater = object : WidgetUpdater {
            override suspend fun updateAllWidgets() = Unit
        }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = api,
            cubaDivisasFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { FetchOutcome.NotModified },
            bccDataSource = null,
            widgetUpdater = updater
        )
        harness.preferencesStore.setWidgetLoading(true)
        SyncRatesWorker.runSyncWork(repo, harness.preferencesStore, updater, true, 0, widgetRefresh = false)
        assertTrue(harness.preferencesStore.isWidgetLoadingFlow.first())
        var scheduled = 0
        SyncRatesWorker.runSyncWork(repo, harness.preferencesStore, updater, true, 0,
            widgetRefresh = true, scheduleWidgetRepaint = { scheduled++ })
        assertEquals(1, scheduled)
        assertFalse(harness.preferencesStore.isWidgetLoadingFlow.first())
        cancel = true
        var cancelled = false
        try {
            SyncRatesWorker.runSyncWork(repo, harness.preferencesStore, updater, true, 0, widgetRefresh = true)
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
        assertFalse(harness.preferencesStore.isWidgetLoadingFlow.first())
    }

    @Test
    fun `widget layout buckets timestamp tiers and dynamic typography adapt across 2x1 to 4x3 sizes`() {
        assertEquals(WidgetLayoutBucket.SIZE_2X1, selectWidgetLayoutBucket(DpSize(142.dp, 62.dp)))
        assertEquals(WidgetLayoutBucket.SIZE_3X1, selectWidgetLayoutBucket(DpSize(220.dp, 64.dp)))
        assertEquals(WidgetLayoutBucket.SIZE_4X1, selectWidgetLayoutBucket(DpSize(316.dp, 64.dp)))
        assertEquals(WidgetLayoutBucket.SIZE_2X2, selectWidgetLayoutBucket(DpSize(150.dp, 146.dp)))
        assertEquals(WidgetLayoutBucket.SIZE_3X2, selectWidgetLayoutBucket(DpSize(236.dp, 146.dp)))
        assertEquals(WidgetLayoutBucket.SIZE_TALL_2X3, selectWidgetLayoutBucket(DpSize(164.dp, 228.dp)))
        assertEquals(WidgetLayoutBucket.SIZE_TALL_2X3, selectWidgetLayoutBucket(DpSize(240.dp, 220.dp)))
        assertEquals(WidgetLayoutBucket.SIZE_4X2, selectWidgetLayoutBucket(DpSize(316.dp, 148.dp)))
        assertEquals(WidgetLayoutBucket.SIZE_4X3, selectWidgetLayoutBucket(DpSize(316.dp, 232.dp)))

        assertFalse(shouldShowWidgetTrend(WidgetLayoutBucket.SIZE_2X1))
        assertFalse(shouldShowWidgetTrend(WidgetLayoutBucket.SIZE_3X1))
        assertFalse(shouldShowWidgetTrend(WidgetLayoutBucket.SIZE_4X1))
        assertFalse(shouldShowWidgetTrend(WidgetLayoutBucket.SIZE_2X2))
        assertFalse(shouldShowWidgetTrend(WidgetLayoutBucket.SIZE_3X2))
        assertFalse(shouldShowWidgetTrend(WidgetLayoutBucket.SIZE_TALL_2X3))
        assertFalse(shouldShowWidgetTrend(WidgetLayoutBucket.SIZE_4X2))
        assertTrue(shouldShowWidgetTrend(WidgetLayoutBucket.SIZE_4X3))

        assertEquals(0, selectWidgetVisibleSecondaryRows(DpSize(142.dp, 62.dp)))
        assertEquals(1, selectWidgetVisibleSecondaryRows(DpSize(220.dp, 64.dp)))
        assertEquals(2, selectWidgetVisibleSecondaryRows(DpSize(316.dp, 64.dp)))
        assertEquals(1, selectWidgetVisibleSecondaryRows(DpSize(150.dp, 146.dp)))
        assertEquals(3, selectWidgetVisibleSecondaryRows(DpSize(236.dp, 146.dp)))
        assertEquals(3, selectWidgetVisibleSecondaryRows(DpSize(164.dp, 228.dp)))
        assertEquals(3, selectWidgetVisibleSecondaryRows(DpSize(316.dp, 148.dp)))
        assertEquals(3, selectWidgetVisibleSecondaryRows(DpSize(316.dp, 232.dp)))

        val scaleCompact = computeWidgetTypeScale(
            size = DpSize(130.dp, 58.dp),
            bucket = WidgetLayoutBucket.SIZE_2X1,
            fontScale = 1.0f,
            smallestScreenWidthDp = 360
        )
        val scale2x2 = computeWidgetTypeScale(
            size = DpSize(150.dp, 146.dp),
            bucket = WidgetLayoutBucket.SIZE_2X2,
            fontScale = 1.0f,
            smallestScreenWidthDp = 360
        )
        val scaleLarge = computeWidgetTypeScale(
            size = DpSize(330.dp, 160.dp),
            bucket = WidgetLayoutBucket.SIZE_4X2,
            fontScale = 1.0f,
            smallestScreenWidthDp = 411
        )
        val scaleHighFont = computeWidgetTypeScale(
            size = DpSize(330.dp, 160.dp),
            bucket = WidgetLayoutBucket.SIZE_4X2,
            fontScale = 1.35f,
            smallestScreenWidthDp = 411
        )
        assertTrue(scale2x2.heroValueSp.value >= scaleCompact.heroValueSp.value)
        assertTrue(scaleLarge.heroValueSp.value > scaleCompact.heroValueSp.value)
        assertTrue(scaleHighFont.heroValueSp.value < scaleLarge.heroValueSp.value)
        assertEquals("365", formatWidgetCupValue(365.0, compactDigits = true))
        assertEquals("365.50", formatWidgetCupValue(365.5, compactDigits = false))

        val refInstant = ZonedDateTime.of(2026, 12, 14, 7, 48, 0, 0, java.time.ZoneOffset.ofHours(-4)).toInstant()
        val havanaTime = refInstant.atZone(HavanaTime.displayZoneFor(refInstant))
        val utcInstant = havanaTime.withZoneSameInstant(ZoneOffset.UTC)
        val micro = Formatters.formatMicroDateTime(utcInstant)
        val short = Formatters.formatShort24hDateTime(utcInstant)
        val full = Formatters.formatCompactDateTime(utcInstant)

        assertEquals("14/12 07:48", micro)
        assertTrue("Short 24h timestamp should stay concise: $short", short.length <= 16)
        assertTrue(short.contains("07:48"))

        assertEquals(micro, selectWidgetTimestamp(DpSize(140.dp, 60.dp), micro, short, full))
        assertEquals(micro, selectWidgetTimestamp(DpSize(220.dp, 144.dp), micro, short, full))
        assertEquals(short, selectWidgetTimestamp(DpSize(260.dp, 140.dp), micro, short, full))
        assertEquals(full, selectWidgetTimestamp(DpSize(316.dp, 148.dp), micro, short, full))
    }

    @Test
    fun `buildOrderedRates always puts primary currency first without duplicates`() {
        val now = ZonedDateTime.of(2026, 12, 14, 7, 48, 0, 0, HavanaTime.ZONE_ID)
        val rates = listOf(
            com.example.domain.model.RateEntry("USD", "Dólar", 970.0, 2.0, now, "api"),
            com.example.domain.model.RateEntry("USD", "Dólar", 970.0, 2.0, now, "api"),
            com.example.domain.model.RateEntry("MLC", "MLC", 640.0, -1.0, now, "api"),
            com.example.domain.model.RateEntry("EUR", "Euro", 1015.0, 3.0, now, "api"),
            com.example.domain.model.RateEntry("CLA", "Clásica", 960.0, 0.5, now, "api")
        )
        val eurFirst = buildOrderedRates(
            WidgetUiData(
                primaryCode = "EUR",
                rates = rates,
                source = DataSourceType.API,
                microTimestampText = "14/12 07:48",
                shortTimestampText = "14 dic 07:48",
                fullTimestampText = "14 dic, 07:48",
                isLoading = false,
                historyPoints = emptyList()
            )
        )
        assertEquals("EUR", eurFirst.first().code)
        assertEquals(4, eurFirst.size)
        assertEquals(eurFirst.size, eurFirst.map { it.code }.distinct().size)

        val claFirst = buildOrderedRates(
            WidgetUiData(
                primaryCode = "CLA",
                rates = rates,
                source = DataSourceType.API,
                microTimestampText = "14/12 07:48",
                shortTimestampText = "14 dic 07:48",
                fullTimestampText = "14 dic, 07:48",
                isLoading = false,
                historyPoints = emptyList()
            )
        )
        assertEquals("CLA", claFirst.first().code)
        assertEquals("USD", claFirst[1].code)
    }

    @Test
    fun `2x2 widget scale adapts compact height so primary card fits without clipping`() {
        val short2x2 = computeWidgetTypeScale(
            size = DpSize(150.dp, 114.dp),
            bucket = WidgetLayoutBucket.SIZE_2X2,
            fontScale = 1.0f,
            smallestScreenWidthDp = 360
        )
        val regular2x2 = computeWidgetTypeScale(
            size = DpSize(150.dp, 146.dp),
            bucket = WidgetLayoutBucket.SIZE_2X2,
            fontScale = 1.0f,
            smallestScreenWidthDp = 360
        )
        assertTrue(short2x2.cardPadV <= 2.dp)
        assertTrue(short2x2.outerPad <= 6.dp)
        assertTrue(short2x2.heroValueSp.value < regular2x2.heroValueSp.value)
        assertTrue(short2x2.heroValueSp.value >= 13f)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `HomeViewModel setPrimaryCurrency normalizes code keeps secondary distinct and updates widgets`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        try {
            val harness = createTestPrefsHarness(context, backgroundScope, "home_currency_sync")
            harness.preferencesStore.setSecondaryAlertCurrency("EUR")
            val widgetUpdated = kotlinx.coroutines.CompletableDeferred<Unit>()
            var widgetUpdateCalls = 0
            val updater = object : WidgetUpdater {
                override suspend fun updateAllWidgets() {
                    widgetUpdateCalls++
                    widgetUpdated.complete(Unit)
                }
            }
            val repo = RatesRepository(
                dao = database.tasasDao(),
                preferencesStore = harness.preferencesStore,
                apiDataSource = FakeTasasCupApiDataSource(
                    ratesHandler = { _, _, _ -> throw IOException("unused") }
                ),
                cubaDivisasFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { FetchOutcome.NotModified },
                bccDataSource = null,
                widgetUpdater = updater
            )
            val vm = HomeViewModel(
                repository = repo,
                preferencesStore = harness.preferencesStore,
                widgetUpdater = updater
            )

            val callsBeforeChange = widgetUpdateCalls
            vm.setPrimaryCurrency("eur")
            kotlinx.coroutines.withTimeout(3_000L) {
                widgetUpdated.await()
            }

            val updatedPrefs = harness.preferencesStore.getPreferencesOnce()
            assertEquals("EUR", updatedPrefs.primaryCurrency)
            assertTrue(updatedPrefs.secondaryAlertCurrency != "EUR")
            assertTrue(widgetUpdateCalls > callsBeforeChange)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
