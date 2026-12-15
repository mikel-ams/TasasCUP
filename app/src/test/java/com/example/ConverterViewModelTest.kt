package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.TasasDatabase
import com.example.data.repository.RatesRepository
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.ui.viewmodel.ConverterViewModel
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ConverterViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Context
    private lateinit var database: TasasDatabase

    private val noOpWidgetUpdater = object : WidgetUpdater {
        override suspend fun updateAllWidgets() = Unit
    }

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, TasasDatabase::class.java)
            .allowMainThreadQueries()
            .setQueryExecutor { it.run() }
            .setTransactionExecutor { it.run() }
            .build()
    }

    @After
    fun teardown() {
        database.close()
        Dispatchers.resetMain()
    }

    private suspend fun buildViewModel(
        harness: TestPrefsHarness,
        usdCup: Double = 360.0,
        eurCup: Double = 380.0
    ): ConverterViewModel {
        val web = FakeRatesDataSource(DataSourceType.WEB) {
            FetchOutcome.Success(sampleSnapshot(usdCup = usdCup, eurCup = eurCup))
        }
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            webDataSource = web,
            telegramDataSource = web,
            apiDataSource = web,
            widgetUpdater = noOpWidgetUpdater
        )
        repo.syncRates(forceRefresh = true)
        return ConverterViewModel(repo, harness.preferencesStore)
    }

    @Test
    fun `converts both directions and preserves input amount on toggle`() = runTest(testDispatcher) {
        val harness = createTestPrefsHarness(context, backgroundScope, "conv_both")
        val vm = buildViewModel(harness, usdCup = 360.0)

        val initial = vm.uiState.first { it.availableRates.isNotEmpty() }
        assertEquals("USD", initial.selectedCurrency)
        assertTrue(initial.foreignToCup)
        assertTrue(initial.isRateAvailable)
        assertEquals("100", initial.inputText)
        assertEquals(36000.0, initial.convertedResult!!, 0.001)

        vm.setQuickAmount("720")
        val afterQuick = vm.uiState.first { it.inputText == "720" }
        assertEquals(259200.0, afterQuick.convertedResult!!, 0.001)

        vm.toggleDirection()
        val afterToggle = vm.uiState.first { !it.foreignToCup }
        assertFalse(afterToggle.foreignToCup)
        assertEquals("720", afterToggle.inputText)
        assertEquals(2.0, afterToggle.convertedResult!!, 0.001)
    }

    @Test
    fun `preserves selected currency without silent fallback when rate is unavailable`() = runTest(testDispatcher) {
        val harness = createTestPrefsHarness(context, backgroundScope, "conv_missing_rate")
        val vm = buildViewModel(harness, usdCup = 360.0, eurCup = 380.0)

        vm.uiState.first { it.availableRates.isNotEmpty() }

        vm.selectCurrency("CAD")
        val state = vm.uiState.first { it.selectedCurrency == "CAD" }
        assertEquals("CAD", state.selectedCurrency)
        assertFalse(state.isRateAvailable)
        assertNull(state.currentRateCup)
        assertNull(state.convertedResult)
    }

    @Test
    fun `validates decimals empty and invalid inputs without showing bogus converted number`() = runTest(testDispatcher) {
        val harness = createTestPrefsHarness(context, backgroundScope, "conv_validation")
        val vm = buildViewModel(harness, usdCup = 350.0)

        vm.uiState.first { it.availableRates.isNotEmpty() }

        // Limpiar deja entrada vacía y resultado nulo (nunca 0.00)
        vm.clear()
        val cleared = vm.uiState.first { it.isInputEmpty }
        assertTrue(cleared.isInputValid)
        assertNull(cleared.convertedResult)

        // Punto inicial se convierte en "0.", seguido de decimales (máximo 2)
        vm.appendDigit(".")
        vm.appendDigit("5")
        vm.appendDigit(".") // segundo punto ignorado
        vm.appendDigit("0")
        vm.appendDigit("9") // tercer decimal ignorado
        val decimalState = vm.uiState.first { it.inputText == "0.50" }
        assertEquals(175.0, decimalState.convertedResult!!, 0.001)

        // Entrada inválida explícita marca isInputValid = false y resultado nulo
        vm.setInputText("12.3.4")
        val invalidState = vm.uiState.first { it.inputText == "12.3.4" }
        assertFalse(invalidState.isInputValid)
        assertNull(invalidState.convertedResult)

        // Backspace sobre entrada de 1 carácter deja vacío
        vm.setInputText("5")
        vm.backspace()
        val backspaced = vm.uiState.first { it.isInputEmpty }
        assertNull(backspaced.convertedResult)
    }
}
