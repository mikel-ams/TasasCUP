package com.example

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import com.example.data.local.db.TasasDatabase
import com.example.data.remote.parser.ElToqueWebParser
import com.example.data.repository.RatesRepository
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.DataSourceType
import com.example.util.Formatters
import com.example.widget.WidgetLayoutBucket
import com.example.widget.WidgetRefreshCoordinator
import com.example.widget.WidgetUiData
import com.example.widget.buildOrderedRates
import com.example.widget.selectWidgetLayoutBucket
import com.example.widget.selectWidgetTimestamp
import com.example.widget.selectWidgetVisibleSecondaryRows
import com.example.widget.shouldShowWidgetTrend
import com.example.worker.SyncRatesWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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
        val failingSource = FakeRatesDataSource(DataSourceType.WEB) {
            throw IOException("Network unreachable")
        }
        val failingTg = FakeRatesDataSource(DataSourceType.TELEGRAM) {
            throw IOException("Telegram unreachable")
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
            webDataSource = failingSource,
            telegramDataSource = failingTg,
            apiDataSource = failingTg,
            widgetUpdater = updater
        )

        harness.preferencesStore.setWidgetLoading(true)
        val attempt0 = SyncRatesWorker.runSyncWork(
            ratesRepository = repo,
            preferencesStore = harness.preferencesStore,
            widgetUpdater = updater,
            forceRefresh = false,
            runAttemptCount = 0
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
            forceRefresh = false,
            runAttemptCount = SyncRatesWorker.MAX_RETRY_ATTEMPTS
        )
        assertEquals(ListenableWorker.Result.failure(), attemptExhausted)
        assertFalse(harness.preferencesStore.isWidgetLoadingFlow.first())
        assertTrue(widgetUpdates >= 3)
    }

    @Test
    fun `widget refresh coordinator always clears loading indicator on success error and cancellation`() = runTest {
        val loadingHistory = mutableListOf<Boolean>()
        var updateCalls = 0

        // 1) Éxito
        WidgetRefreshCoordinator.runRefresh(
            setWidgetLoading = { loadingHistory += it },
            updateWidgets = { updateCalls++ },
            syncAction = { /* ok */ }
        )
        assertEquals(listOf(true, false), loadingHistory)
        assertEquals(2, updateCalls)

        // 2) Error en sincronización + error en updateWidgets
        loadingHistory.clear()
        var threwSyncError = false
        try {
            WidgetRefreshCoordinator.runRefresh(
                setWidgetLoading = { loadingHistory += it },
                updateWidgets = { throw RuntimeException("Widget crash") },
                syncAction = { throw IOException("Sync crash") }
            )
        } catch (_: IOException) {
            threwSyncError = true
        }
        assertTrue(threwSyncError)
        assertEquals(listOf(true, false), loadingHistory)

        // 3) Cancelación durante sincronización
        loadingHistory.clear()
        var threwCancel = false
        try {
            WidgetRefreshCoordinator.runRefresh(
                setWidgetLoading = { loadingHistory += it },
                updateWidgets = { },
                syncAction = { throw CancellationException("User cancelled") }
            )
        } catch (_: CancellationException) {
            threwCancel = true
        }
        assertTrue(threwCancel)
        assertEquals(listOf(true, false), loadingHistory)
    }

    @Test
    fun `widget layout buckets and timestamp tiers adapt across 3x1 to 4x3 max sizes`() {
        assertEquals(WidgetLayoutBucket.SIZE_3X1, selectWidgetLayoutBucket(DpSize(220.dp, 64.dp)))
        assertEquals(WidgetLayoutBucket.SIZE_4X1, selectWidgetLayoutBucket(DpSize(316.dp, 64.dp)))
        assertEquals(WidgetLayoutBucket.SIZE_3X2, selectWidgetLayoutBucket(DpSize(220.dp, 144.dp)))
        // Vista angosta y alta nunca activa 4x3 ni gráfico de tendencia
        assertEquals(WidgetLayoutBucket.SIZE_3X2, selectWidgetLayoutBucket(DpSize(240.dp, 220.dp)))
        assertEquals(WidgetLayoutBucket.SIZE_4X2, selectWidgetLayoutBucket(DpSize(316.dp, 148.dp)))
        assertEquals(WidgetLayoutBucket.SIZE_4X3, selectWidgetLayoutBucket(DpSize(316.dp, 232.dp)))

        // La tendencia solo se muestra en 4x3
        assertFalse(shouldShowWidgetTrend(WidgetLayoutBucket.SIZE_3X1))
        assertFalse(shouldShowWidgetTrend(WidgetLayoutBucket.SIZE_4X1))
        assertFalse(shouldShowWidgetTrend(WidgetLayoutBucket.SIZE_3X2))
        assertFalse(shouldShowWidgetTrend(WidgetLayoutBucket.SIZE_4X2))
        assertTrue(shouldShowWidgetTrend(WidgetLayoutBucket.SIZE_4X3))

        assertEquals(1, selectWidgetVisibleSecondaryRows(DpSize(220.dp, 64.dp)))
        assertEquals(2, selectWidgetVisibleSecondaryRows(DpSize(316.dp, 64.dp)))
        assertEquals(2, selectWidgetVisibleSecondaryRows(DpSize(220.dp, 144.dp)))
        assertEquals(4, selectWidgetVisibleSecondaryRows(DpSize(220.dp, 170.dp)))
        assertEquals(3, selectWidgetVisibleSecondaryRows(DpSize(316.dp, 148.dp)))
        assertEquals(4, selectWidgetVisibleSecondaryRows(DpSize(316.dp, 170.dp)))
        assertEquals(3, selectWidgetVisibleSecondaryRows(DpSize(316.dp, 232.dp)))
        assertEquals(4, selectWidgetVisibleSecondaryRows(DpSize(316.dp, 260.dp)))

        val havanaTime = ZonedDateTime.of(2026, 12, 14, 7, 48, 0, 0, ElToqueWebParser.HAVANA)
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
        val now = ZonedDateTime.of(2026, 12, 14, 7, 48, 0, 0, ElToqueWebParser.HAVANA)
        val rates = listOf(
            com.example.domain.model.RateEntry("USD", "Dólar", 970.0, 2.0, now, "web"),
            com.example.domain.model.RateEntry("USD", "Dólar", 970.0, 2.0, now, "web"),
            com.example.domain.model.RateEntry("MLC", "MLC", 640.0, -1.0, now, "web"),
            com.example.domain.model.RateEntry("EUR", "Euro", 1015.0, 3.0, now, "web"),
            com.example.domain.model.RateEntry("CLA", "Clásica", 960.0, 0.5, now, "web")
        )
        val eurFirst = buildOrderedRates(
            WidgetUiData(
                primaryCode = "EUR",
                rates = rates,
                source = DataSourceType.WEB,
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
                source = DataSourceType.WEB,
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
}
