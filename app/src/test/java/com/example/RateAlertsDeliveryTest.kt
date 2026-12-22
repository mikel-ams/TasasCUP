package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.TasasDatabase
import com.example.data.repository.RatesRepository
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.RateEntry
import com.example.domain.model.WebSnapshot
import com.example.notifications.AlertDeliveryResult
import com.example.notifications.RateAlertNotifier
import com.example.notifications.TriggeredRateAlert
import com.example.util.HavanaTime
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
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RateAlertsDeliveryTest {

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
    fun `alert token stays pending when notification permission is denied or delivery fails and deduplicates after success`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "alerts_delivery_tracking")
        harness.preferencesStore.setIncludeBccOfficial(false)
        harness.preferencesStore.setRateAlertsEnabled(true)
        harness.preferencesStore.updateRateAlertRule("USD", enabled = true, thresholdCup = 360.0)

        val now = ZonedDateTime.of(2026, 12, 20, 11, 0, 0, 0, HavanaTime.ZONE_ID)
        val apiSource = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                sampleWorkerResult(
                    snapshot = WebSnapshot(
                        informal = listOf(RateEntry("USD", "Dólar", 370.0, 2.0, now, "api")),
                        formal = emptyList(),
                        source = DataSourceType.API,
                        informalTimestamp = now
                    )
                )
            }
        )

        var mode = "denied"
        var deliveredCount = 0
        val notifier = object : RateAlertNotifier {
            override fun notifyAlerts(alerts: List<TriggeredRateAlert>) = Unit
            override fun notifyAlertsWithResult(alerts: List<TriggeredRateAlert>): AlertDeliveryResult =
                when (mode) {
                    "denied" -> AlertDeliveryResult(
                        deliveredTokens = emptySet(),
                        failedTokens = alerts.mapTo(mutableSetOf()) { it.triggerToken() },
                        permissionDenied = true
                    )
                    "failed" -> AlertDeliveryResult(
                        deliveredTokens = emptySet(),
                        failedTokens = alerts.mapTo(mutableSetOf()) { it.triggerToken() },
                        permissionDenied = false
                    )
                    else -> {
                        deliveredCount += alerts.size
                        AlertDeliveryResult(
                            deliveredTokens = alerts.mapTo(mutableSetOf()) { it.triggerToken() }
                        )
                    }
                }
        }

        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = apiSource,
            cubaDivisasFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { FetchOutcome.NotModified },
            bccDataSource = null,
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit },
            clockMillis = { now.toInstant().toEpochMilli() },
            rateAlertNotifier = notifier
        )

        // 1) Permiso denegado -> no marcar USD como disparada
        repo.syncRates(forceRefresh = true)
        assertFalse("USD" in harness.preferencesStore.getPreferencesOnce().triggeredAlertCurrencies)

        // 2) Fallo de entrega -> sigue pendiente
        mode = "failed"
        repo.syncRates(forceRefresh = true)
        assertFalse("USD" in harness.preferencesStore.getPreferencesOnce().triggeredAlertCurrencies)

        // 3) Entrega confirmada -> se marca disparada y no duplica en la siguiente sincronización
        mode = "ok"
        repo.syncRates(forceRefresh = true)
        assertEquals(1, deliveredCount)
        assertTrue("USD" in harness.preferencesStore.getPreferencesOnce().triggeredAlertCurrencies)

        repo.syncRates(forceRefresh = true)
        assertEquals(1, deliveredCount)
    }

    @Test
    fun `stale rates never trigger alert notifications`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "alerts_skip_stale")
        harness.preferencesStore.setIncludeBccOfficial(false)
        harness.preferencesStore.setRateAlertsEnabled(true)
        harness.preferencesStore.updateRateAlertRule("USD", enabled = true, thresholdCup = 360.0)

        val now = ZonedDateTime.of(2026, 12, 20, 11, 0, 0, 0, HavanaTime.ZONE_ID)
        val staleTs = now.minusHours(30)
        val apiSource = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                sampleWorkerResult(
                    snapshot = WebSnapshot(
                        informal = listOf(RateEntry("USD", "Dólar", 380.0, 5.0, staleTs, "api")),
                        formal = emptyList(),
                        source = DataSourceType.API,
                        informalTimestamp = staleTs
                    ),
                    stale = true
                )
            }
        )
        var calls = 0
        val notifier = object : RateAlertNotifier {
            override fun notifyAlerts(alerts: List<TriggeredRateAlert>) {
                calls += alerts.size
            }
        }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = apiSource,
            cubaDivisasFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { FetchOutcome.NotModified },
            bccDataSource = null,
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit },
            clockMillis = { now.toInstant().toEpochMilli() },
            rateAlertNotifier = notifier
        )

        repo.syncRates(forceRefresh = true)
        assertEquals(0, calls)
        assertTrue(harness.preferencesStore.getPreferencesOnce().triggeredAlertCurrencies.isEmpty())
    }
}
