package com.example

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.TasasDatabase
import com.example.data.repository.RatesRepository
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.AlertCurrencies
import com.example.domain.model.AppAccentPalette
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.RateAlertRule
import com.example.domain.model.RateAlertType
import com.example.domain.model.RateEntry
import com.example.domain.model.UserPreferences
import com.example.domain.model.WebSnapshot
import com.example.notifications.RateAlertEvaluator
import com.example.notifications.RateAlertNotifier
import com.example.notifications.TriggeredRateAlert
import com.example.ui.theme.darkColorSchemeFor
import com.example.ui.theme.lightColorSchemeFor
import com.example.ui.viewmodel.HistoryViewModel
import com.example.util.Formatters
import com.example.util.HavanaTime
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
    fun `all currency accent palettes persist and resolve distinct color schemes`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "palette_check")
        val expectedCount = AppAccentPalette.entries.size
        val lightPrimaries = AppAccentPalette.entries.map { lightColorSchemeFor(it).primary }.toSet()
        val darkPrimaries = AppAccentPalette.entries.map { darkColorSchemeFor(it).primary }.toSet()
        assertEquals(5, expectedCount)
        assertEquals(expectedCount, lightPrimaries.size)
        assertEquals(expectedCount, darkPrimaries.size)

        AppAccentPalette.entries.forEach { palette ->
            harness.preferencesStore.setAccentPalette(palette)
            assertEquals(palette, harness.preferencesStore.getPreferencesOnce().accentPalette)
        }
    }

    @Test
    fun `currency symbols map correctly for foreign and Cuban currencies`() {
        assertEquals("$", Formatters.currencySymbol("USD"))
        assertEquals("$", Formatters.currencySymbol("CAD"))
        assertEquals("€", Formatters.currencySymbol("EUR"))
        assertEquals("£", Formatters.currencySymbol("GBP"))
        assertEquals("¢", Formatters.currencySymbol("CENT"))
        assertEquals("₱", Formatters.currencySymbol("CUP"))
        assertEquals("₱", Formatters.currencySymbol("MXN"))
        assertEquals("₱", Formatters.currencySymbol("DOP"))
        assertEquals("$", Formatters.currencySymbol("MLC"))
        assertEquals("$", Formatters.currencySymbol("CLA"))
        assertEquals("$", Formatters.currencySymbol("CLASICA"))
        assertEquals("$ Clásica", Formatters.currencyBadgeLabel("CLA"))
        assertEquals("€ EUR", Formatters.currencyBadgeLabel("EUR"))
    }

    @Test
    fun `formatDelta returns em dash when delta is unavailable instead of zero`() {
        assertEquals("—", Formatters.formatDelta(null))
        assertEquals("—", Formatters.formatDelta(Double.NaN))
        assertEquals("0.00", Formatters.formatDelta(0.0))
        assertEquals("+2.50", Formatters.formatDelta(2.5))
        assertEquals("-1.25", Formatters.formatDelta(-1.25))
    }

    @Test
    fun `rate alert evaluator fires on crossing above threshold, deduplicates, and rearms when dropping below`() {
        val now = ZonedDateTime.of(2026, 12, 14, 9, 0, 0, 0, HavanaTime.ZONE_ID)
        val ratesAbove = listOf(
            RateEntry("USD", "Dólar", 385.0, 2.0, now, "api"),
            RateEntry("EUR", "Euro", 400.0, 1.0, now, "api"),
            RateEntry("CLA", "Clásica", 375.0, 0.5, now, "api"),
            RateEntry("MLC", "MLC", 270.0, 0.0, now, "api")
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

        val first = RateAlertEvaluator.evaluate(ratesAbove, prefs)
        assertEquals(listOf("USD", "CLA"), first.alertsToFire.map { it.code })
        assertEquals(setOf("USD", "CLA"), first.updatedTriggeredCodes)

        val second = RateAlertEvaluator.evaluate(
            ratesAbove,
            prefs.copy(triggeredAlertCurrencies = first.updatedTriggeredCodes)
        )
        assertTrue(second.alertsToFire.isEmpty())
        assertEquals(setOf("USD", "CLA"), second.updatedTriggeredCodes)

        val ratesDropped = ratesAbove.map {
            if (it.code == "USD") it.copy(cup = 378.0) else it
        }
        val third = RateAlertEvaluator.evaluate(
            ratesDropped,
            prefs.copy(triggeredAlertCurrencies = second.updatedTriggeredCodes)
        )
        assertTrue(third.alertsToFire.isEmpty())
        assertEquals(setOf("CLA"), third.updatedTriggeredCodes)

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
        harness.preferencesStore.setIncludeBccOfficial(false)
        harness.preferencesStore.setRateAlertsEnabled(true)
        harness.preferencesStore.updateRateAlertRule("USD", enabled = true, thresholdCup = 360.0)
        harness.preferencesStore.updateRateAlertRule("MLC", enabled = true, thresholdCup = 280.0)

        val now = ZonedDateTime.of(2026, 12, 14, 9, 30, 0, 0, HavanaTime.ZONE_ID)
        val apiSource = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                sampleWorkerResult(
                    snapshot = WebSnapshot(
                        informal = listOf(
                            RateEntry("USD", "Dólar", 365.0, 1.5, now, "api"),
                            RateEntry("MLC", "MLC", 275.0, 0.0, now, "api")
                        ),
                        formal = emptyList(),
                        source = DataSourceType.API,
                        informalTimestamp = now
                    )
                )
            }
        )
        val delivered = mutableListOf<TriggeredRateAlert>()
        val fakeNotifier = object : RateAlertNotifier {
            override fun notifyAlerts(alerts: List<TriggeredRateAlert>) {
                delivered += alerts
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
            rateAlertNotifier = fakeNotifier
        )

        repo.syncRates(forceRefresh = true)
        assertEquals(1, delivered.size)
        assertEquals("USD", delivered.first().code)

        repo.syncRates(forceRefresh = true)
        assertEquals(1, delivered.size)

        harness.preferencesStore.updateRateAlertRule("USD", enabled = true, thresholdCup = 362.0)
        repo.syncRates(forceRefresh = true)
        assertEquals(2, delivered.size)
    }

    @Test
    fun `observeMultiCurrencyHistory returns ordered USD EUR MLC series for interactive charts`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "multi_history_charts")
        harness.preferencesStore.setIncludeBccOfficial(false)
        val day1 = ZonedDateTime.of(2026, 12, 12, 10, 0, 0, 0, HavanaTime.ZONE_ID)
        val day2 = ZonedDateTime.of(2026, 12, 13, 10, 0, 0, 0, HavanaTime.ZONE_ID)
        var callCount = 0

        val apiSource = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                callCount++
                val ts = if (callCount == 1) day1 else day2
                val offset = if (callCount == 1) 0.0 else 5.0
                sampleWorkerResult(
                    snapshot = WebSnapshot(
                        informal = listOf(
                            RateEntry("USD", "Dólar", 350.0 + offset, 1.0, ts, "api"),
                            RateEntry("EUR", "Euro", 365.0 + offset, 1.5, ts, "api"),
                            RateEntry("MLC", "MLC", 270.0 + offset, 0.5, ts, "api")
                        ),
                        formal = emptyList(),
                        source = DataSourceType.API,
                        informalTimestamp = ts
                    )
                )
            }
        )

        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = apiSource,
            cubaDivisasFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { FetchOutcome.NotModified },
            bccDataSource = null,
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit }
        )

        repo.syncRates(forceRefresh = true)
        repo.syncRates(forceRefresh = true)

        val series = repo.observeMultiCurrencyHistory(listOf("USD", "EUR", "MLC")).first()
        assertEquals(listOf(350.0, 355.0), series["USD"]?.map { it.cup })
        assertEquals(listOf(365.0, 370.0), series["EUR"]?.map { it.cup })
        assertEquals(listOf(270.0, 275.0), series["MLC"]?.map { it.cup })
    }

    @Test
    fun `rate alert evaluator supports inclusive target and rise-by-amount on arbitrary secondary currency`() {
        val now = ZonedDateTime.of(2026, 12, 14, 11, 0, 0, 0, HavanaTime.ZONE_ID)
        val rates = listOf(
            RateEntry("USD", "Dólar", 380.0, 1.0, now, "api"),
            RateEntry("CAD", "Dólar Canadiense", 265.0, 5.0, now, "api")
        )
        val prefs = UserPreferences(
            primaryCurrency = "USD",
            secondaryAlertCurrency = "CAD",
            rateAlertsEnabled = true,
            rateAlertRules = mapOf(
                "USD" to RateAlertRule(
                    code = "USD",
                    enabled = true,
                    thresholdCup = 380.0,
                    inclusiveThreshold = true,
                    riseEnabled = true,
                    riseAmountCup = 10.0,
                    baselineCup = 370.0
                ),
                "CAD" to RateAlertRule(
                    code = "CAD",
                    enabled = false,
                    thresholdCup = null,
                    inclusiveThreshold = true,
                    riseEnabled = true,
                    riseAmountCup = 5.0,
                    baselineCup = null
                )
            )
        )

        val first = RateAlertEvaluator.evaluate(rates, prefs)
        assertEquals(2, first.alertsToFire.size)
        assertTrue(first.alertsToFire.any { it.code == "USD" && it.alertType == RateAlertType.REACHES_TARGET })
        assertTrue(first.alertsToFire.any { it.code == "USD" && it.alertType == RateAlertType.RISES_BY_AMOUNT })
        assertEquals(265.0, first.baselinesToSeed["CAD"] ?: 0.0, 0.001)
        assertTrue("USD" in first.updatedTriggeredCodes)
        assertTrue(AlertCurrencies.riseTriggerToken("USD") in first.updatedTriggeredCodes)

        val seededPrefs = prefs.copy(
            triggeredAlertCurrencies = first.updatedTriggeredCodes,
            rateAlertRules = prefs.rateAlertRules.toMutableMap().apply {
                this["CAD"] = getValue("CAD").copy(baselineCup = 265.0)
            }
        )
        val cadRisen = rates.map { if (it.code == "CAD") it.copy(cup = 270.0) else it }
        val second = RateAlertEvaluator.evaluate(cadRisen, seededPrefs)
        assertEquals(1, second.alertsToFire.size)
        assertEquals("CAD", second.alertsToFire.single().code)
        assertEquals(RateAlertType.RISES_BY_AMOUNT, second.alertsToFire.single().alertType)
        assertEquals(5.0, second.alertsToFire.single().riseAmountCup ?: 0.0, 0.001)

        val cadDropped = rates.map { if (it.code == "CAD") it.copy(cup = 268.0) else it }
        val third = RateAlertEvaluator.evaluate(
            cadDropped,
            seededPrefs.copy(triggeredAlertCurrencies = second.updatedTriggeredCodes)
        )
        assertTrue(third.alertsToFire.isEmpty())
        assertFalse(AlertCurrencies.riseTriggerToken("CAD") in third.updatedTriggeredCodes)
    }

    @Test
    fun `preferences store and repository auto-seed rise baseline and alert when currency X increases`() = runTest {
        val harness = createTestPrefsHarness(context, backgroundScope, "rise_seed_repo")
        harness.preferencesStore.setIncludeBccOfficial(false)
        harness.preferencesStore.setRateAlertsEnabled(true)
        harness.preferencesStore.setSecondaryAlertCurrency("ZELLE")
        harness.preferencesStore.updateRateAlertConfig(
            code = "ZELLE",
            targetEnabled = false,
            thresholdCup = null,
            inclusiveThreshold = true,
            riseEnabled = true,
            riseAmountCup = 8.0,
            baselineCup = null
        )

        var currentZelle = 350.0
        val day = ZonedDateTime.of(2026, 12, 14, 12, 0, 0, 0, HavanaTime.ZONE_ID)
        var step = 0
        val apiSource = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                step++
                val ts = day.plusMinutes(step.toLong())
                sampleWorkerResult(
                    snapshot = WebSnapshot(
                        informal = listOf(
                            RateEntry("USD", "Dólar", 360.0, 0.0, ts, "api"),
                            RateEntry("ZELLE", "Zelle", currentZelle, 1.0, ts, "api")
                        ),
                        formal = emptyList(),
                        source = DataSourceType.API,
                        informalTimestamp = ts
                    )
                )
            }
        )
        val delivered = mutableListOf<TriggeredRateAlert>()
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = apiSource,
            cubaDivisasFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { FetchOutcome.NotModified },
            bccDataSource = null,
            widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit },
            clockMillis = { day.plusMinutes(5).toInstant().toEpochMilli() },
            rateAlertNotifier = object : RateAlertNotifier {
                override fun notifyAlerts(alerts: List<TriggeredRateAlert>) {
                    delivered += alerts
                }
            }
        )

        repo.syncRates(forceRefresh = true)
        assertTrue(delivered.isEmpty())
        val afterSeed = harness.preferencesStore.getPreferencesOnce()
        assertEquals("ZELLE", afterSeed.secondaryAlertCurrency)
        assertEquals(350.0, afterSeed.rateAlertRules["ZELLE"]?.baselineCup ?: 0.0, 0.001)

        currentZelle = 358.0
        repo.syncRates(forceRefresh = true)
        assertEquals(1, delivered.size)
        assertEquals("ZELLE", delivered.single().code)
        assertEquals(RateAlertType.RISES_BY_AMOUNT, delivered.single().alertType)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `history viewmodel exposes and toggles all available currencies in comparison chart`() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val vmStore = ViewModelStore()
        try {
            val harness = createTestPrefsHarness(context, backgroundScope, "history_all_currencies")
            harness.preferencesStore.setIncludeBccOfficial(false)
            val day1 = ZonedDateTime.of(2026, 12, 15, 10, 0, 0, 0, HavanaTime.ZONE_ID)
            val day2 = ZonedDateTime.of(2026, 12, 16, 10, 0, 0, 0, HavanaTime.ZONE_ID)
            var call = 0
            val apiSource = FakeTasasCupApiDataSource(
                ratesHandler = { _, _, _ ->
                    call++
                    val ts = if (call == 1) day1 else day2
                    val offset = if (call == 1) 0.0 else 4.0
                    sampleWorkerResult(
                        snapshot = WebSnapshot(
                            informal = listOf(
                                RateEntry("USD", "Dólar", 360.0 + offset, 1.0, ts, "api"),
                                RateEntry("EUR", "Euro", 380.0 + offset, 1.0, ts, "api"),
                                RateEntry("MLC", "MLC", 270.0 + offset, 0.5, ts, "api"),
                                RateEntry("CLA", "Clásica", 355.0 + offset, 0.5, ts, "api"),
                                RateEntry("CAD", "Dólar Canadiense", 240.0 + offset, 1.0, ts, "api"),
                                RateEntry("ZELLE", "Zelle", 358.0 + offset, 1.0, ts, "api")
                            ),
                            formal = emptyList(),
                            source = DataSourceType.API,
                            informalTimestamp = ts
                        )
                    )
                }
            )
            val repo = RatesRepository(
                dao = database.tasasDao(),
                preferencesStore = harness.preferencesStore,
                apiDataSource = apiSource,
                cubaDivisasFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { FetchOutcome.NotModified },
                bccDataSource = null,
                widgetUpdater = object : WidgetUpdater { override suspend fun updateAllWidgets() = Unit }
            )

            repo.syncRates(forceRefresh = true)
            repo.syncRates(forceRefresh = true)

            val factory = object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    HistoryViewModel(repo, harness.preferencesStore) as T
            }
            val vm = ViewModelProvider(vmStore, factory)[HistoryViewModel::class.java]
            val initial = vm.uiState.first {
                "ZELLE" in it.compareCurrencies && (it.comparisonSeries["CAD"]?.size ?: 0) == 2
            }
            assertEquals(listOf("USD", "EUR", "MLC", "CLA", "CAD", "ZELLE"), initial.compareCurrencies)
            assertEquals(setOf("USD", "EUR", "MLC"), initial.visibleComparisonCodes)
            assertEquals(listOf(240.0, 244.0), initial.comparisonSeries["CAD"]?.map { it.cup })

            vm.toggleComparisonCurrency("CAD")
            vm.toggleComparisonCurrency("ZELLE")
            val updated = vm.uiState.first { "CAD" in it.visibleComparisonCodes && "ZELLE" in it.visibleComparisonCodes }
            assertTrue("CAD" in updated.visibleComparisonCodes)
            assertTrue("ZELLE" in updated.visibleComparisonCodes)
        } finally {
            vmStore.clear()
            Dispatchers.resetMain()
        }
    }
}
