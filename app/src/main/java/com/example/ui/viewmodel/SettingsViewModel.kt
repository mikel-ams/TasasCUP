package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.repository.RatesRepository
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.AlertCurrencies
import com.example.domain.model.AppAccentPalette
import com.example.domain.model.DataSourceType
import com.example.domain.model.SyncSourcePreference
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserPreferences
import com.example.worker.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import javax.inject.Inject

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val availableCurrencies: List<String> = listOf("USD", "EUR", "CAD", "ZELLE", "MXN", "CLA", "MLC"),
    val currentRatesByCode: Map<String, Double> = emptyMap(),
    val lastReadSource: DataSourceType? = null,
    val lastReadTimestamp: ZonedDateTime? = null,
    val lastFormalTimestamp: ZonedDateTime? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesStore: UserPreferencesStore,
    private val syncScheduler: SyncScheduler,
    private val widgetUpdater: WidgetUpdater,
    repository: RatesRepository
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesStore.preferencesFlow,
        repository.observeKnownCurrencyCodes(),
        repository.observeLatestRates()
    ) { prefs, known, latestBundle ->
        val currencies = (listOf("USD", "EUR", "CLA", "MLC") + known + listOf("CAD", "ZELLE", "MXN"))
            .distinct()
        val ratesMap = latestBundle?.informal.orEmpty().associate { entry ->
            AlertCurrencies.normalizeCode(entry.code) to entry.cup
        }
        SettingsUiState(
            preferences = prefs,
            availableCurrencies = currencies,
            currentRatesByCode = ratesMap,
            lastReadSource = latestBundle?.informalSource,
            lastReadTimestamp = latestBundle?.informalTimestamp,
            lastFormalTimestamp = latestBundle?.formalTimestamp
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    fun setPrimaryCurrency(code: String) {
        viewModelScope.launch {
            preferencesStore.setPrimaryCurrency(code)
            runCatching { widgetUpdater.updateAllWidgets() }
        }
    }

    fun setSyncIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            preferencesStore.setSyncIntervalMinutes(minutes)
            syncScheduler.schedulePeriodicSync(minutes)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferencesStore.setThemeMode(mode)
        }
    }

    fun setAccentPalette(palette: AppAccentPalette) {
        viewModelScope.launch {
            preferencesStore.setAccentPalette(palette)
            runCatching { widgetUpdater.updateAllWidgets() }
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setUseDynamicColor(enabled)
            runCatching { widgetUpdater.updateAllWidgets() }
        }
    }

    fun setRateAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setRateAlertsEnabled(enabled)
        }
    }

    fun updateRateAlertRule(code: String, enabled: Boolean, thresholdCup: Double?) {
        viewModelScope.launch {
            preferencesStore.updateRateAlertRule(
                code = code,
                enabled = enabled,
                thresholdCup = thresholdCup
            )
        }
    }

    fun setSyncSourcePreference(pref: SyncSourcePreference) {
        viewModelScope.launch {
            preferencesStore.setSyncSourcePreference(pref)
        }
    }

    fun setIncludeBccOfficial(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setIncludeBccOfficial(enabled)
        }
    }

    fun saveApiKey(apiKey: String) {
        viewModelScope.launch {
            preferencesStore.setElToqueApiKey(apiKey)
        }
    }

    fun clearApiKey() {
        viewModelScope.launch {
            preferencesStore.clearElToqueApiKey()
        }
    }
}
