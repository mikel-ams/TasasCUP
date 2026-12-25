package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.repository.RatesBundle
import com.example.data.repository.RatesRepository
import com.example.data.repository.SyncResult
import com.example.data.repository.WidgetUpdater
import com.example.domain.model.AlertCurrencies
import com.example.domain.model.ApiDataStatus
import com.example.domain.model.RateHistoryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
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
    val detailHistory7d: List<RateHistoryPoint> = emptyList(),
    val isRefreshing: Boolean = false,
    val isInitialLoading: Boolean = true,
    val errorMessage: String? = null,
    val usedFallbackNotice: Boolean = false,
    val apiStatus: ApiDataStatus = ApiDataStatus.UNKNOWN,
    val isStale: Boolean = false,
    val isDegraded: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.IDLE
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: RatesRepository,
    private val preferencesStore: UserPreferencesStore,
    private val widgetUpdater: WidgetUpdater
) : ViewModel() {

    private val selectedTab = MutableStateFlow(MarketTab.INFORMAL)
    private val selectedDetailCode = MutableStateFlow<String?>(null)
    private val isRefreshing = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val usedFallbackNotice = MutableStateFlow(false)
    private val hasAttemptedInitialSync = MutableStateFlow(false)
    private val syncStatus = MutableStateFlow(SyncStatus.IDLE)

    private val detailHistory7dFlow = selectedDetailCode.flatMapLatest { code ->
        if (code.isNullOrBlank()) {
            flowOf(emptyList())
        } else {
            repository.observeHistoryForCurrency(code, System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L).map { points ->
                if (points.isEmpty()) {
                    emptyList()
                } else {
                    val latestTs = points.maxOf { it.timestampEpochMillis }
                    val anchor = maxOf(System.currentTimeMillis(), latestTs)
                    val cutoff7d = anchor - 7L * 24L * 60L * 60L * 1000L
                    points.filter { it.timestampEpochMillis >= cutoff7d }
                }
            }
        }
    }

    private val statusBundleFlow = combine(
        isRefreshing,
        errorMessage,
        usedFallbackNotice,
        hasAttemptedInitialSync,
        syncStatus
    ) { refreshing, error, fallback, attempted, status ->
        HomeSyncMeta(refreshing, error, fallback, attempted, status)
    }

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observeLatestRates(),
        preferencesStore.preferencesFlow,
        selectedTab,
        selectedDetailCode,
        detailHistory7dFlow,
        statusBundleFlow
    ) { values ->
        val bundle = values[0] as RatesBundle?
        val prefs = values[1] as com.example.domain.model.UserPreferences
        val tab = values[2] as MarketTab
        val detail = values[3] as String?
        @Suppress("UNCHECKED_CAST")
        val history7d = values[4] as List<RateHistoryPoint>
        val syncMeta = values[5] as HomeSyncMeta

        HomeUiState(
            bundle = bundle,
            primaryCurrency = prefs.primaryCurrency,
            selectedTab = tab,
            selectedDetailCode = detail,
            detailHistory7d = history7d,
            isRefreshing = syncMeta.refreshing,
            isInitialLoading = bundle == null && !syncMeta.attempted,
            errorMessage = syncMeta.error,
            usedFallbackNotice = syncMeta.fallback,
            apiStatus = bundle?.apiStatus ?: ApiDataStatus.UNKNOWN,
            isStale = bundle?.isStale == true,
            isDegraded = bundle?.isDegraded == true,
            syncStatus = if (syncMeta.refreshing) SyncStatus.SYNCING else syncMeta.status
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState()
    )

    private data class HomeSyncMeta(
        val refreshing: Boolean,
        val error: String?,
        val fallback: Boolean,
        val attempted: Boolean,
        val status: SyncStatus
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
            val normalized = AlertCurrencies.normalizeCode(code)
            if (normalized.isBlank()) return@launch
            try {
                preferencesStore.setPrimaryCurrency(normalized)
                val currentPrefs = preferencesStore.getPreferencesOnce()
                if (AlertCurrencies.normalizeCode(currentPrefs.secondaryAlertCurrency) == normalized) {
                    val available = uiState.value.bundle?.informal.orEmpty()
                        .map { AlertCurrencies.normalizeCode(it.code) }
                    val fallbackSecondary = available.firstOrNull { it != normalized }
                        ?: AlertCurrencies.SUPPORTED.firstOrNull { it != normalized }
                        ?: if (normalized == "EUR") "USD" else "EUR"
                    preferencesStore.setSecondaryAlertCurrency(fallbackSecondary)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                errorMessage.value = "No se pudo guardar la divisa principal"
                return@launch
            }
            try {
                widgetUpdater.updateAllWidgets()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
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
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                errorMessage.value = "No se pudo completar la actualización"
                syncStatus.value = SyncStatus.FAILED
            } finally {
                isRefreshing.value = false
                hasAttemptedInitialSync.value = true
            }
        }
    }
}
