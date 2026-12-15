package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.TasasDatabase
import com.example.data.remote.parser.ElToqueWebParser
import com.example.data.repository.RatesRepository
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.AlertCurrencies
import com.example.domain.model.AppAccentPalette
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.RateAlertRule
import com.example.domain.model.RateEntry
import com.example.domain.model.UserPreferences
import com.example.domain.model.WebSnapshot
import com.example.notifications.RateAlertEvaluator
import com.example.notifications.RateAlertNotifier
import com.example.notifications.TriggeredRateAlert
import com.example.ui.theme.darkColorSchemeFor
import com.example.ui.theme.lightColorSchemeFor
import com.example.util.Formatters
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
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RateAlertAndUiDefaultsTest {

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
    fun `defaults use USD as primary currency and native Caribe Teal accent palette`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "defaults_check")
        val prefs = harness.preferencesStore.getPreferencesOnce()
        assertEquals("USD", prefs.primaryCurrency)
        assertFalse(prefs.useDynamicColor)
        assertEquals(AppAccentPalette.CARIBE_TEAL, prefs.accentPalette)
        assertFalse(prefs.rateAlertsEnabled)
    }

    @Test
    fun `all four currency accent palettes persist and resolve distinct color schemes`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "palette_check")
        val lightPrimaries = AppAccentPalette.entries.map { lightColorSchemeFor(it).primary }.toSet()
        val darkPrimaries = AppAccentPalette.entries.map { darkColorSchemeFor(it).primary }.toSet()
        assertEquals(4, lightPrimaries.size)
        assertEquals(4, darkPrimaries.size)

        AppAccentPalette.entries.forEach { palette ->
            harness.preferencesStore.setAccentPalette(palette)
            assertEquals(palette, harness.preferencesStore.getPreferencesOnce().accentPalette)
        }
    }

    @Test
    fun `currency symbols map correctly for foreign and Cuban currencies`() {
        assertEquals("$", Formatters.currencySymbol("USD"))
        assertEquals("€", Formatters.currencySymbol("EUR"))
        assertEquals("£", Formatters.currencySymbol("GBP"))
        assertEquals("¢", Formatters.currencySymbol("CENT"))
        assertEquals("$", Formatters.currencySymbol("CUP"))
        assertEquals("$", Formatters.currencySymbol("MLC"))
        assertEquals("$", Formatters.currencySymbol("CLA"))
        assertEquals("$", Formatters.currencySymbol("CLASICA"))
        assertEquals("$ Clásica", Formatters.currencyBadgeLabel("CLA"))
        assertEquals("€ EUR", Formatters.currencyBadgeLabel("EUR"))
    }

    @Test
    fun `rate alert evaluator fires on crossing above threshold, deduplicates, and rearms when dropping below`() {
        val now = ZonedDateTime.of(2026, 12, 14, 9, 0, 0, 0, ElToqueWebParser.HAVANA)
        val ratesAbove = listOf(
            RateEntry("USD", "Dólar", 385.0, 2.0, now, "web"),
            RateEntry("EUR", "Euro", 400.0, 1.0, now, "web"),
            RateEntry("CLA", "Clásica", 375.0, 0.5, now, "web"),
            RateEntry("MLC", "MLC", 270.0, 0.0, now, "web")
        )
        val prefs = UserPreferences(
            rateAlertsEnabled = true,
            rateAlertRules = mapOf(
                AlertCurrencies.USD to RateAlertRule(AlertCurrencies.USD, enabled = true, thresholdCup = 380.0),
                AlertCurrencies.EUR to RateAlertRule(AlertCurrencies.EUR, enabled = true, thresholdCup = 400.0),
                AlertCurrencies.CLASICA to RateAlertRule(AlertCurrencies.CLASICA, enabled = true, thresholdCup = 370.0),
                AlertCurrencies.MLC to RateAlertRule(AlertCurrencies.MLC, enabled = false, thresholdCup = 250.0)
            )
        )

        // First evaluation: USD (385 > 380) and CLA (375 > 370) fire; EUR (400 == 400) does not; MLC disabled.
        val first = RateAlertEvaluator.evaluate(ratesAbove, prefs)
        assertEquals(listOf("USD", "CLA"), first.alertsToFire.map { it.code })
        assertEquals(setOf("USD", "CLA"), first.updatedTriggeredCodes)

        // Second evaluation with same rates: deduplicated, no new alerts fire.
        val second = RateAlertEvaluator.evaluate(
            ratesAbove,
            prefs.copy(triggeredAlertCurrencies = first.updatedTriggeredCodes)
        )
        assertTrue(second.alertsToFire.isEmpty())
        assertEquals(setOf("USD", "CLA"), second.updatedTriggeredCodes)

        // USD drops to 378 (<= 380): rearms USD while keeping CLA triggered.
        val ratesDropped = ratesAbove.map {
            if (it.code == "USD") it.copy(cup = 378.0) else it
        }
        val third = RateAlertEvaluator.evaluate(
            ratesDropped,
            prefs.copy(triggeredAlertCurrencies = second.updatedTriggeredCodes)
        )
        assertTrue(third.alertsToFire.isEmpty())
        assertEquals(setOf("CLA"), third.updatedTriggeredCodes)

        // USD rises back to 382 (> 380): fires USD again.
        val ratesRebounded = ratesAbove.map {
            if (it.code == "USD") it.copy(cup = 382.0) else it
        }
        val fourth = RateAlertEvaluator.evaluate(
            ratesRebounded,
            prefs.copy(triggeredAlertCurrencies = third.updatedTriggeredCodes)
        )
        assertEquals(listOf("USD"), fourth.alertsToFire.map { it.code })
    }

    @Test
    fun `repository sync dispatches local threshold alert notifications and avoids duplicate triggers`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "repo_alerts")
        harness.preferencesStore.setRateAlertsEnabled(true)
        harness.preferencesStore.updateRateAlertRule("USD", enabled = true, thresholdCup = 360.0)
        harness.preferencesStore.updateRateAlertRule("MLC", enabled = true, thresholdCup = 280.0)

        val now = ZonedDateTime.of(2026, 12, 14, 9, 30, 0, 0, ElToqueWebParser.HAVANA)
        val webSource = FakeRatesDataSource(DataSourceType.WEB) {
            FetchOutcome.Success(
                WebSnapshot(
                    informal = listOf(
                        RateEntry("USD", "Dólar", 365.0, 1.5, now, "web"),
                        RateEntry("MLC", "MLC", 275.0, 0.0, now, "web")
                    ),
                    formal = emptyList(),
                    source = DataSourceType.WEB,
                    informalTimestamp = now
                )
            )
        }
        val delivered = mutableListOf<TriggeredRateAlert>()
        val fakeNotifier = object : RateAlertNotifier {
            override fun notifyAlerts(alerts: List<TriggeredRateAlert>) {
                delivered += alerts
            }
        }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            webDataSource = webSource,
            telegramDataSource = FakeRatesDataSource(DataSourceType.TELEGRAM) { FetchOutcome.NotModified },
            apiDataSource = FakeRatesDataSource(DataSourceType.API) { FetchOutcome.NotModified },
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit },
            rateAlertNotifier = fakeNotifier
        )

        repo.syncRates(forceRefresh = true)
        assertEquals(1, delivered.size)
        assertEquals("USD", delivered.first().code)

        // Second sync with same rates must not fire duplicate notification
        repo.syncRates(forceRefresh = true)
        assertEquals(1, delivered.size)

        // Updating the USD threshold rearms the alert on next sync
        harness.preferencesStore.updateRateAlertRule("USD", enabled = true, thresholdCup = 362.0)
        repo.syncRates(forceRefresh = true)
        assertEquals(2, delivered.size)
    }

    @Test
    fun `observeMultiCurrencyHistory returns ordered USD EUR MLC series for interactive charts`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "multi_history_charts")
        val day1 = ZonedDateTime.of(2026, 12, 12, 10, 0, 0, 0, ElToqueWebParser.HAVANA)
        val day2 = ZonedDateTime.of(2026, 12, 13, 10, 0, 0, 0, ElToqueWebParser.HAVANA)
        var callCount = 0

        val webSource = FakeRatesDataSource(DataSourceType.WEB) {
            callCount++
            val ts = if (callCount == 1) day1 else day2
            val offset = if (callCount == 1) 0.0 else 5.0
            FetchOutcome.Success(
                WebSnapshot(
                    informal = listOf(
                        RateEntry("USD", "Dólar", 350.0 + offset, 1.0, ts, "web"),
                        RateEntry("EUR", "Euro", 365.0 + offset, 1.5, ts, "web"),
                        RateEntry("MLC", "MLC", 270.0 + offset, 0.5, ts, "web")
                    ),
                    formal = emptyList(),
                    source = DataSourceType.WEB,
                    informalTimestamp = ts
                )
            )
        }

        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            webDataSource = webSource,
            telegramDataSource = FakeRatesDataSource(DataSourceType.TELEGRAM) { FetchOutcome.NotModified },
            apiDataSource = FakeRatesDataSource(DataSourceType.API) { FetchOutcome.NotModified },
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit }
        )

        repo.syncRates(forceRefresh = true)
        repo.syncRates(forceRefresh = true)

        val series = repo.observeMultiCurrencyHistory(listOf("USD", "EUR", "MLC")).first()
        assertEquals(listOf(350.0, 355.0), series["USD"]?.map { it.cup })
        assertEquals(listOf(365.0, 370.0), series["EUR"]?.map { it.cup })
        assertEquals(listOf(270.0, 275.0), series["MLC"]?.map { it.cup })
    }
}
