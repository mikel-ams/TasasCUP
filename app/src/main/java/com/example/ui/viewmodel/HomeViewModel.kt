package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.repository.RatesBundle
import com.example.data.repository.RatesRepository
import com.example.data.repository.SyncResult
import com.example.domain.model.DataSourceType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class MarketTab {
    INFORMAL,
    FORMAL
}

enum class SyncStatus {
    IDLE,
    SYNCING,
    UPDATED,
    UP_TO_DATE,
    FAILED
}

data class HomeUiState(
    val bundle: RatesBundle? = null,
    val primaryCurrency: String = "USD",
    val selectedTab: MarketTab = MarketTab.INFORMAL,
    val selectedDetailCode: String? = null,
    val isRefreshing: Boolean = false,
    val isInitialLoading: Boolean = true,
    val errorMessage: String? = null,
    val usedFallbackNotice: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.IDLE
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: RatesRepository,
    private val preferencesStore: UserPreferencesStore
) : ViewModel() {

    private val selectedTab = MutableStateFlow(MarketTab.INFORMAL)
    private val selectedDetailCode = MutableStateFlow<String?>(null)
    private val isRefreshing = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val usedFallbackNotice = MutableStateFlow(false)
    private val hasAttemptedInitialSync = MutableStateFlow(false)
    private val syncStatus = MutableStateFlow(SyncStatus.IDLE)

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observeLatestRates(),
        preferencesStore.preferencesFlow,
        selectedTab,
        selectedDetailCode,
        isRefreshing,
        errorMessage,
        usedFallbackNotice,
        hasAttemptedInitialSync,
        syncStatus
    ) { values ->
        val bundle = values[0] as RatesBundle?
        val prefs = values[1] as com.example.domain.model.UserPreferences
        val tab = values[2] as MarketTab
        val detail = values[3] as String?
        val refreshing = values[4] as Boolean
        val error = values[5] as String?
        val fallback = values[6] as Boolean
        val attempted = values[7] as Boolean
        val status = values[8] as SyncStatus

        HomeUiState(
            bundle = bundle,
            primaryCurrency = prefs.primaryCurrency,
            selectedTab = tab,
            selectedDetailCode = detail,
            isRefreshing = refreshing,
            isInitialLoading = bundle == null && !attempted,
            errorMessage = error,
            usedFallbackNotice = fallback,
            syncStatus = if (refreshing) SyncStatus.SYNCING else status
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    init {
        refresh(forceRefresh = false)
    }

    fun selectTab(tab: MarketTab) {
        selectedTab.value = tab
    }

    fun openDetail(code: String?) {
        selectedDetailCode.value = code
    }

    fun setPrimaryCurrency(code: String) {
        viewModelScope.launch {
            preferencesStore.setPrimaryCurrency(code)
        }
    }

    fun dismissError() {
        errorMessage.value = null
        usedFallbackNotice.value = false
    }

    fun refresh(forceRefresh: Boolean = true) {
        if (isRefreshing.value) return
        viewModelScope.launch {
            isRefreshing.value = true
            syncStatus.value = SyncStatus.SYNCING
            errorMessage.value = null
            try {
                when (val result = repository.syncRates(forceRefresh = forceRefresh)) {
                    is SyncResult.Updated -> {
                        usedFallbackNotice.value = result.usedFallback
                        syncStatus.value = SyncStatus.UPDATED
                    }
                    is SyncResult.UpToDate -> {
                        usedFallbackNotice.value = false
                        syncStatus.value = SyncStatus.UP_TO_DATE
                    }
                    is SyncResult.Failure -> {
                        errorMessage.value = result.message
                        syncStatus.value = SyncStatus.FAILED
                    }
                }
            } finally {
                isRefreshing.value = false
                hasAttemptedInitialSync.value = true
            }
        }
    }
}
