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
        harness.preferencesStore.setIncludeBccOfficial(false)
        val api = FakeTasasCupApiDataSource(
            ratesHandler = { _, _, _ ->
                sampleWorkerResult(snapshot = sampleSnapshot(usdCup = usdCup, eurCup = eurCup, formalRates = emptyList()))
            }
        )
        val repo = RatesRepository(
            dao = database.tasasDao(),
            preferencesStore = harness.preferencesStore,
            apiDataSource = api,
            cubaDivisasFallback = FakeRatesDataSource(DataSourceType.CUBADIVISAS) { FetchOutcome.NotModified },
            bccDataSource = null,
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

    @Test
    fun `applies street rate offset to base rate before multiply or divide and validates positive effective rate`() = runTest(testDispatcher) {
        val harness = createTestPrefsHarness(context, backgroundScope, "conv_offset")
        val vm = buildViewModel(harness, usdCup = 970.0)

        val baseState = vm.uiState.first { it.availableRates.isNotEmpty() }
        assertEquals(970.0, baseState.baseRateCup!!, 0.001)
        assertEquals(970.0, baseState.currentRateCup!!, 0.001)
        assertEquals(97000.0, baseState.convertedResult!!, 0.001)

        // +20 CUP sobre tasa base -> 990 CUP -> 100 * 990 = 99000
        vm.adjustRateOffset(10.0)
        vm.adjustRateOffset(10.0)
        val plus20 = vm.uiState.first { it.rateOffsetCup == 20.0 }
        assertTrue(plus20.isOffsetValid)
        assertTrue(plus20.isRateAvailable)
        assertEquals("+20", plus20.rateOffsetText)
        assertEquals(990.0, plus20.currentRateCup!!, 0.001)
        assertEquals(99000.0, plus20.convertedResult!!, 0.001)

        // -20 CUP manual -> 950 CUP -> al invertir a CUP -> USD: 1900 / 950 = 2.0
        vm.setRateOffsetText("-20")
        vm.setQuickAmount("1900")
        vm.toggleDirection()
        val minus20Inverse = vm.uiState.first {
            it.rateOffsetCup == -20.0 && !it.foreignToCup && it.inputText == "1900"
        }
        assertTrue(minus20Inverse.isOffsetValid)
        assertEquals(950.0, minus20Inverse.currentRateCup!!, 0.001)
        assertEquals(2.0, minus20Inverse.convertedResult!!, 0.001)

        // Ajuste que lleva la tasa efectiva a <= 0 debe invalidar y anular el resultado
        vm.setRateOffsetText("-970")
        val zeroRate = vm.uiState.first { it.rateOffsetText == "-970" }
        assertFalse(zeroRate.isOffsetValid)
        assertFalse(zeroRate.isRateAvailable)
        assertNull(zeroRate.currentRateCup)
        assertNull(zeroRate.convertedResult)

        // Reinicio restaura la tasa base 970 CUP
        vm.resetRateOffset()
        val resetState = vm.uiState.first { it.rateOffsetText.isEmpty() && it.isOffsetValid }
        assertEquals(0.0, resetState.rateOffsetCup, 0.001)
        assertEquals(970.0, resetState.currentRateCup!!, 0.001)
        assertEquals(1900.0 / 970.0, resetState.convertedResult!!, 0.001)
    }

    @Test
    fun `enforces logical input and calculation limits with alert flags`() = runTest(testDispatcher) {
        val harness = createTestPrefsHarness(context, backgroundScope, "conv_limits")
        val vm = buildViewModel(harness, usdCup = 1_500.0)

        vm.uiState.first { it.availableRates.isNotEmpty() }

        // Monto dentro del límite pero cuyo resultado supera MAX_RESULT_AMOUNT (1T) -> RESULT_MAX
        vm.setInputText("900000000")
        val resultOverflow = vm.uiState.first { it.inputText == "900000000" }
        assertEquals(com.example.ui.viewmodel.ConverterLimitAlert.RESULT_MAX, resultOverflow.limitAlert)
        assertNull(resultOverflow.convertedResult)

        // Intentar superar MAX_INPUT_AMOUNT -> INPUT_MAX
        vm.setInputText("1000000000")
        val inputOverflow = vm.uiState.first { it.inputText == "1000000000" }
        assertEquals(com.example.ui.viewmodel.ConverterLimitAlert.INPUT_MAX, inputOverflow.limitAlert)
        assertNull(inputOverflow.convertedResult)

        // Limpiar quita la alerta
        vm.clear()
        val cleared = vm.uiState.first { it.isInputEmpty }
        assertNull(cleared.limitAlert)

        // Monto válido normal sin alerta
        vm.setQuickAmount("250")
        val normal = vm.uiState.first { it.inputText == "250" }
        assertNull(normal.limitAlert)
        assertEquals(375_000.0, normal.convertedResult!!, 0.001)
    }
}
