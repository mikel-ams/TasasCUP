package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.repository.RatesRepository
import com.example.domain.model.AlertCurrencies
import com.example.domain.model.DataSourceType
import com.example.domain.model.RateEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToLong

enum class ConverterLimitAlert {
    INPUT_MAX,
    RESULT_MAX
}

data class ConverterUiState(
    val inputText: String = "100",
    val selectedCurrency: String = "USD",
    val foreignToCup: Boolean = true,
    val availableRates: List<RateEntry> = emptyList(),
    val baseRateCup: Double? = null,
    val rateOffsetText: String = "",
    val rateOffsetCup: Double = 0.0,
    val currentRateCup: Double? = null,
    val isOffsetValid: Boolean = true,
    val convertedResult: Double? = null,
    val isInputEmpty: Boolean = false,
    val isInputValid: Boolean = true,
    val limitAlert: ConverterLimitAlert? = null,
    val informalSource: DataSourceType? = null,
    val informalTimestamp: ZonedDateTime? = null,
    val isInformalApproximate: Boolean = false,
    val isStale: Boolean = false
) {
    val isRateAvailable: Boolean
        get() = baseRateCup != null && baseRateCup.isFinite() && baseRateCup > 0.0 &&
            isOffsetValid && currentRateCup != null && currentRateCup.isFinite() && currentRateCup > 0.0
}

@HiltViewModel
class ConverterViewModel @Inject constructor(
    repository: RatesRepository,
    preferencesStore: UserPreferencesStore
) : ViewModel() {

    private val inputText = MutableStateFlow("100")
    private val selectedCurrency = MutableStateFlow("USD")
    private val foreignToCup = MutableStateFlow(true)
    private val rateOffsetText = MutableStateFlow("")
    private val inputLimitHit = MutableStateFlow(false)
    private var userSelectedExplicitly = false

    init {
        viewModelScope.launch {
            val primary = preferencesStore.preferencesFlow.first().primaryCurrency
            if (!userSelectedExplicitly && primary.isNotBlank()) {
                selectedCurrency.value = AlertCurrencies.normalizeCode(primary)
            }
        }
    }

    private data class InputParams(
        val rawInput: String,
        val currency: String,
        val isForeignToCup: Boolean,
        val rawOffset: String,
        val hitInputLimit: Boolean
    )

    val uiState: StateFlow<ConverterUiState> = combine(
        combine(inputText, selectedCurrency, foreignToCup, rateOffsetText, inputLimitHit, ::InputParams),
        repository.observeLatestRates(includeHistoricalRange = false)
    ) { params, bundle ->
        val rates = bundle?.informal.orEmpty()
        val normalizedCurrency = AlertCurrencies.normalizeCode(params.currency)
        // Nunca cambiar silenciosamente de moneda cuando falta cotización para la moneda elegida.
        val chosen = rates.firstOrNull { AlertCurrencies.normalizeCode(it.code) == normalizedCurrency }
        val baseRate = chosen?.cup?.takeIf { it.isFinite() && it > 0.0 }

        val parsedOffset = parseSignedOffset(params.rawOffset.trim())
        val offsetSyntaxValid = parsedOffset != null
        val appliedOffset = parsedOffset ?: 0.0
        val effectiveRate = if (baseRate != null && offsetSyntaxValid) {
            (baseRate + appliedOffset).takeIf { it.isFinite() && it > 0.0 }
        } else {
            null
        }
        val offsetValid = offsetSyntaxValid && (baseRate == null || effectiveRate != null)

        val trimmed = params.rawInput.trim()
        val isEmpty = trimmed.isEmpty()
        val parsedAmount = parseValidAmount(trimmed)
        val exceedsInputMax = parsedAmount != null && parsedAmount > MAX_INPUT_AMOUNT
        val isValid = isEmpty || parsedAmount != null

        val rawResult = if (effectiveRate != null && offsetValid && parsedAmount != null && !exceedsInputMax) {
            val computed = if (params.isForeignToCup) {
                parsedAmount * effectiveRate
            } else {
                parsedAmount / effectiveRate
            }
            computed.takeIf { it.isFinite() }
        } else {
            null
        }
        val exceedsResultMax = rawResult != null && rawResult > MAX_RESULT_AMOUNT
        val finalResult = if (exceedsResultMax) null else rawResult

        val alert = when {
            exceedsInputMax || params.hitInputLimit -> ConverterLimitAlert.INPUT_MAX
            exceedsResultMax -> ConverterLimitAlert.RESULT_MAX
            else -> null
        }

        ConverterUiState(
            inputText = params.rawInput,
            selectedCurrency = normalizedCurrency,
            foreignToCup = params.isForeignToCup,
            availableRates = rates,
            baseRateCup = baseRate,
            rateOffsetText = params.rawOffset,
            rateOffsetCup = appliedOffset,
            currentRateCup = effectiveRate,
            isOffsetValid = offsetValid,
            convertedResult = finalResult,
            isInputEmpty = isEmpty,
            isInputValid = isValid,
            limitAlert = alert,
            informalSource = bundle?.informalSource,
            informalTimestamp = bundle?.informalTimestamp,
            isInformalApproximate = bundle?.isInformalApproximate ?: false,
            isStale = bundle?.isStale ?: false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ConverterUiState()
    )

    fun selectCurrency(code: String) {
        val normalized = AlertCurrencies.normalizeCode(code)
        if (normalized.isNotEmpty()) {
            userSelectedExplicitly = true
            selectedCurrency.value = normalized
        }
    }

    fun toggleDirection() {
        // Conserva el monto introducido al invertir el sentido de la conversión.
        foreignToCup.value = !foreignToCup.value
    }

    fun adjustRateOffset(delta: Double) {
        if (!delta.isFinite()) return
        val current = parseSignedOffset(rateOffsetText.value.trim()) ?: 0.0
        val next = current + delta
        rateOffsetText.value = formatOffsetText(next)
    }

    fun setRateOffsetText(raw: String) {
        val normalized = raw.trim().replace(',', '.')
        if (normalized.length <= MAX_OFFSET_LENGTH) {
            rateOffsetText.value = normalized
        }
    }

    fun resetRateOffset() {
        rateOffsetText.value = ""
    }

    fun setInputText(raw: String) {
        val normalized = raw.trim().replace(',', '.')
        if (normalized.length > MAX_INPUT_LENGTH) {
            inputLimitHit.value = true
            return
        }
        val parsed = parseValidAmount(normalized)
        if (parsed != null && parsed > MAX_INPUT_AMOUNT) {
            inputLimitHit.value = true
            inputText.value = normalized
            return
        }
        inputLimitHit.value = false
        inputText.value = normalized
    }

    fun appendDigit(digit: String) {
        val normalizedDigit = if (digit == ",") "." else digit
        if (normalizedDigit != "." && (normalizedDigit.length != 1 || normalizedDigit[0] !in '0'..'9')) {
            return
        }

        val current = inputText.value
        if (parseValidAmount(current) == null && current.isNotEmpty() && !current.endsWith('.')) {
            // Si había un texto inválido previo, reinicia con el nuevo carácter válido.
            inputLimitHit.value = false
            inputText.value = if (normalizedDigit == ".") "0." else normalizedDigit
            return
        }

        if (normalizedDigit == ".") {
            if (!current.contains('.')) {
                val candidate = if (current.isEmpty()) "0." else "$current."
                if (candidate.length <= MAX_INPUT_LENGTH) {
                    inputLimitHit.value = false
                    inputText.value = candidate
                } else {
                    inputLimitHit.value = true
                }
            }
            return
        }

        if (current == "0") {
            inputLimitHit.value = false
            inputText.value = normalizedDigit
            return
        }

        val dotIdx = current.indexOf('.')
        if (dotIdx >= 0 && current.length - dotIdx > 2) return
        val candidate = current + normalizedDigit
        val parsedCandidate = parseValidAmount(candidate)
        if (candidate.length > MAX_INPUT_LENGTH || (parsedCandidate != null && parsedCandidate > MAX_INPUT_AMOUNT)) {
            inputLimitHit.value = true
            return
        }
        inputLimitHit.value = false
        inputText.value = candidate
    }

    fun backspace() {
        inputLimitHit.value = false
        val current = inputText.value
        inputText.value = if (current.length <= 1) "" else current.dropLast(1)
    }

    fun clear() {
        inputLimitHit.value = false
        inputText.value = ""
    }

    fun setQuickAmount(amount: String) {
        val normalized = amount.trim().replace(',', '.')
        val parsed = parseValidAmount(normalized) ?: return
        if (parsed > MAX_INPUT_AMOUNT) {
            inputLimitHit.value = true
            return
        }
        inputLimitHit.value = false
        inputText.value = normalized
    }

    private fun parseValidAmount(raw: String): Double? {
        if (raw.isEmpty()) return null
        if (!VALID_DECIMAL_REGEX.matches(raw)) return null
        val value = raw.toDoubleOrNull() ?: return null
        return value.takeIf { it.isFinite() && it >= 0.0 }
    }

    private fun parseSignedOffset(raw: String): Double? {
        if (raw.isEmpty() || raw == "+" || raw == "-") return 0.0
        if (!VALID_SIGNED_OFFSET_REGEX.matches(raw)) return null
        val value = raw.toDoubleOrNull() ?: return null
        return value.takeIf { it.isFinite() }
    }

    private fun formatOffsetText(value: Double): String {
        if (!value.isFinite() || abs(value) < 0.005) return ""
        val sign = if (value > 0) "+" else "-"
        val absVal = abs(value)
        return if (abs(absVal - absVal.roundToLong()) < 0.005) {
            "$sign${absVal.roundToLong()}"
        } else {
            val rounded = (absVal * 100.0).roundToLong() / 100.0
            "$sign$rounded"
        }
    }

    companion object {
        const val MAX_INPUT_AMOUNT = 999_999_999.99
        const val MAX_RESULT_AMOUNT = 999_999_999_999.99
        private const val MAX_INPUT_LENGTH = 12
        private const val MAX_OFFSET_LENGTH = 10
        private val VALID_DECIMAL_REGEX = Regex("""^\d+(\.\d*)?$""")
        private val VALID_SIGNED_OFFSET_REGEX = Regex("""^[+-]?\d+(\.\d*)?$""")
    }
}
