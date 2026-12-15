package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.repository.RatesRepository
import com.example.domain.model.RateEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ConverterUiState(
    val inputText: String = "100",
    val selectedCurrency: String = "USD",
    val foreignToCup: Boolean = true,
    val availableRates: List<RateEntry> = emptyList(),
    val currentRateCup: Double? = null,
    val convertedResult: Double? = null,
    val isInputEmpty: Boolean = false,
    val isInputValid: Boolean = true
) {
    val isRateAvailable: Boolean
        get() = currentRateCup != null && currentRateCup.isFinite() && currentRateCup > 0.0
}

@HiltViewModel
class ConverterViewModel @Inject constructor(
    repository: RatesRepository,
    preferencesStore: UserPreferencesStore
) : ViewModel() {

    private val inputText = MutableStateFlow("100")
    private val selectedCurrency = MutableStateFlow("USD")
    private val foreignToCup = MutableStateFlow(true)
    private var userSelectedExplicitly = false

    init {
        viewModelScope.launch {
            val primary = preferencesStore.preferencesFlow.first().primaryCurrency
            if (!userSelectedExplicitly && primary.isNotBlank()) {
                selectedCurrency.value = primary.uppercase()
            }
        }
    }

    val uiState: StateFlow<ConverterUiState> = combine(
        inputText,
        selectedCurrency,
        foreignToCup,
        repository.observeLatestRates()
    ) { rawInput, currency, isForeignToCup, bundle ->
        val rates = bundle?.informal.orEmpty()
        val normalizedCurrency = currency.trim().uppercase()
        // Nunca cambiar silenciosamente de moneda cuando falta cotización para la moneda elegida.
        val chosen = rates.firstOrNull { it.code.equals(normalizedCurrency, ignoreCase = true) }
        val rateValue = chosen?.cup?.takeIf { it.isFinite() && it > 0.0 }

        val trimmed = rawInput.trim()
        val isEmpty = trimmed.isEmpty()
        val parsedAmount = parseValidAmount(trimmed)
        val isValid = isEmpty || parsedAmount != null

        val result = if (rateValue != null && parsedAmount != null) {
            val computed = if (isForeignToCup) {
                parsedAmount * rateValue
            } else {
                parsedAmount / rateValue
            }
            computed.takeIf { it.isFinite() }
        } else {
            null
        }

        ConverterUiState(
            inputText = rawInput,
            selectedCurrency = normalizedCurrency,
            foreignToCup = isForeignToCup,
            availableRates = rates,
            currentRateCup = rateValue,
            convertedResult = result,
            isInputEmpty = isEmpty,
            isInputValid = isValid
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ConverterUiState()
    )

    fun selectCurrency(code: String) {
        val normalized = code.trim().uppercase()
        if (normalized.isNotEmpty()) {
            userSelectedExplicitly = true
            selectedCurrency.value = normalized
        }
    }

    fun toggleDirection() {
        // Conserva el monto introducido al invertir el sentido de la conversión.
        foreignToCup.value = !foreignToCup.value
    }

    fun setInputText(raw: String) {
        val normalized = raw.trim().replace(',', '.')
        if (normalized.length <= MAX_INPUT_LENGTH) {
            inputText.value = normalized
        }
    }

    fun appendDigit(digit: String) {
        val normalizedDigit = if (digit == ",") "." else digit
        if (normalizedDigit != "." && (normalizedDigit.length != 1 || normalizedDigit[0] !in '0'..'9')) {
            return
        }

        val current = inputText.value
        if (parseValidAmount(current) == null && current.isNotEmpty() && !current.endsWith('.')) {
            // Si había un texto inválido previo, reinicia con el nuevo carácter válido.
            inputText.value = if (normalizedDigit == ".") "0." else normalizedDigit
            return
        }

        if (normalizedDigit == ".") {
            if (!current.contains('.')) {
                val candidate = if (current.isEmpty()) "0." else "$current."
                if (candidate.length <= MAX_INPUT_LENGTH) {
                    inputText.value = candidate
                }
            }
            return
        }

        if (current == "0") {
            inputText.value = normalizedDigit
            return
        }

        val dotIdx = current.indexOf('.')
        if (dotIdx >= 0 && current.length - dotIdx > 2) return
        if (current.length >= MAX_INPUT_LENGTH) return
        inputText.value = current + normalizedDigit
    }

    fun backspace() {
        val current = inputText.value
        inputText.value = if (current.length <= 1) "" else current.dropLast(1)
    }

    fun clear() {
        inputText.value = ""
    }

    fun setQuickAmount(amount: String) {
        val normalized = amount.trim().replace(',', '.')
        if (parseValidAmount(normalized) != null) {
            inputText.value = normalized
        }
    }

    private fun parseValidAmount(raw: String): Double? {
        if (raw.isEmpty()) return null
        if (!VALID_DECIMAL_REGEX.matches(raw)) return null
        val value = raw.toDoubleOrNull() ?: return null
        return value.takeIf { it.isFinite() && it >= 0.0 }
    }

    companion object {
        private const val MAX_INPUT_LENGTH = 12
        private val VALID_DECIMAL_REGEX = Regex("""^\d+(\.\d*)?$""")
    }
}
