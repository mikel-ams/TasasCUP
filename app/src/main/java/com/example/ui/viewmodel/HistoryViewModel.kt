package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.remote.parser.BccRatesParser
import com.example.data.repository.RatesRepository
import com.example.domain.model.RateHistoryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class HistoryMarketMode {
    INFORMAL,
    OFFICIAL_BCC
}

enum class HistoryRange(val days: Long?) {
    SEVEN_DAYS(7L),
    THIRTY_DAYS(30L),
    ALL(null)
}

enum class HistoryChartMode {
    SINGLE,
    COMPARE_MAJOR
}

data class HistoryUiState(
    val marketMode: HistoryMarketMode = HistoryMarketMode.INFORMAL,
    val selectedBccSegment: String = BccRatesParser.SEGMENT_DEFAULT,
    val availableBccSegments: List<String> = emptyList(),
    val selectedCurrency: String = "USD",
    val availableCurrencies: List<String> = listOf("USD", "EUR", "MLC", "CLA", "CAD", "ZELLE", "MXN"),
    val compareCurrencies: List<String> = MAJOR_COMPARISON_CURRENCIES,
    val selectedRange: HistoryRange = HistoryRange.THIRTY_DAYS,
    val chartMode: HistoryChartMode = HistoryChartMode.COMPARE_MAJOR,
    val visibleComparisonCodes: Set<String> = MAJOR_COMPARISON_CURRENCIES.toSet(),
    val comparisonSeries: Map<String, List<RateHistoryPoint>> = emptyMap(),
    val points: List<RateHistoryPoint> = emptyList(),
    val minCup: Double? = null,
    val maxCup: Double? = null,
    val avgCup: Double? = null,
    val periodDeltaCup: Double? = null,
    val periodDeltaPercent: Double? = null
) {
    companion object {
        val MAJOR_COMPARISON_CURRENCIES: List<String> = listOf("USD", "EUR", "MLC")
        val DEFAULT_BCC_CURRENCIES: List<String> = listOf("USD", "EUR", "CAD", "GBP", "MXN")
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repository: RatesRepository,
    private val preferencesStore: UserPreferencesStore
) : ViewModel() {

    private val marketMode = MutableStateFlow(HistoryMarketMode.INFORMAL)
    private val selectedBccSegment = MutableStateFlow(BccRatesParser.SEGMENT_DEFAULT)
    private val selectedInformalCurrency = MutableStateFlow("USD")
    private val selectedOfficialCurrency = MutableStateFlow("USD")
    private val selectedRange = MutableStateFlow(HistoryRange.THIRTY_DAYS)
    private val chartMode = MutableStateFlow(HistoryChartMode.COMPARE_MAJOR)
    private val visibleInformalComparison =
        MutableStateFlow(HistoryUiState.MAJOR_COMPARISON_CURRENCIES.toSet())
    private val visibleOfficialComparison =
        MutableStateFlow<Set<String>>(emptySet())

    init {
        viewModelScope.launch {
            selectedInformalCurrency.value = preferencesStore.preferencesFlow.first().primaryCurrency
        }
    }

    private val knownInformalCurrenciesFlow = repository.observeKnownCurrencyCodes()
    private val knownOfficialCurrenciesFlow = repository.observeKnownOfficialCurrencies()
    private val knownOfficialSegmentsFlow = repository.observeKnownOfficialSegments()

    private val effectiveBccSegmentFlow = combine(
        selectedBccSegment,
        knownOfficialSegmentsFlow
    ) { chosen, known ->
        when {
            known.isEmpty() -> chosen
            chosen in known -> chosen
            else -> known.first()
        }
    }

    private val effectiveOfficialCurrenciesFlow = knownOfficialCurrenciesFlow.map { known ->
        val ordered = (listOf("USD", "EUR", "CAD", "GBP", "MXN")
            .filter { it in known } + known)
            .distinct()
        ordered.ifEmpty { HistoryUiState.DEFAULT_BCC_CURRENCIES }
    }

    private val effectiveBccCompareCurrenciesFlow = effectiveOfficialCurrenciesFlow.map { available ->
        available.take(3).ifEmpty { listOf("USD", "EUR", "CAD") }
    }

    private val effectiveSingleCurrencyFlow = combine(
        marketMode,
        selectedInformalCurrency,
        selectedOfficialCurrency,
        effectiveOfficialCurrenciesFlow
    ) { mode, informalCode, officialCode, availableOfficial ->
        if (mode == HistoryMarketMode.INFORMAL) {
            informalCode
        } else {
            if (officialCode in availableOfficial) officialCode else availableOfficial.first()
        }
    }

    private val singleHistoryFlow = combine(
        marketMode,
        effectiveSingleCurrencyFlow,
        effectiveBccSegmentFlow
    ) { mode, code, segment ->
        Triple(mode, code, segment)
    }.flatMapLatest { (mode, code, segment) ->
        if (mode == HistoryMarketMode.INFORMAL) {
            repository.observeHistoryForCurrency(code)
        } else {
            repository.observeOfficialHistoryForCurrency(code, segment)
        }
    }

    private val comparisonHistoryFlow = combine(
        marketMode,
        effectiveBccSegmentFlow,
        effectiveBccCompareCurrenciesFlow
    ) { mode, segment, bccCompareCodes ->
        Triple(mode, segment, bccCompareCodes)
    }.flatMapLatest { (mode, segment, bccCompareCodes) ->
        if (mode == HistoryMarketMode.INFORMAL) {
            repository.observeMultiCurrencyHistory(HistoryUiState.MAJOR_COMPARISON_CURRENCIES)
        } else {
            repository.observeOfficialMultiCurrencyHistory(bccCompareCodes, segment)
        }
    }

    private val filtersFlow = combine(
        marketMode,
        effectiveBccSegmentFlow,
        effectiveSingleCurrencyFlow,
        selectedRange,
        chartMode
    ) { mode, segment, currency, range, modeChart ->
        HistoryFilters(mode, segment, currency, range, modeChart)
    }

    private val metadataFlow = combine(
        knownInformalCurrenciesFlow,
        effectiveOfficialCurrenciesFlow,
        knownOfficialSegmentsFlow,
        effectiveBccCompareCurrenciesFlow,
        combine(visibleInformalComparison, visibleOfficialComparison) { inf, off -> inf to off }
    ) { knownInformal, availableOfficial, availableSegments, bccCompare, visiblePair ->
        HistoryMetadata(
            knownInformal = knownInformal,
            availableOfficial = availableOfficial,
            availableSegments = availableSegments,
            bccCompare = bccCompare,
            visibleInformal = visiblePair.first,
            visibleOfficial = visiblePair.second
        )
    }

    val uiState: StateFlow<HistoryUiState> = combine(
        filtersFlow,
        metadataFlow,
        singleHistoryFlow,
        comparisonHistoryFlow
    ) { filters, meta, rawPoints, rawComparison ->
        val cutoff = filters.range.days?.let { days ->
            System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
        }
        val filtered = filterByCutoff(rawPoints, cutoff)

        val compareCodes = if (filters.marketMode == HistoryMarketMode.INFORMAL) {
            HistoryUiState.MAJOR_COMPARISON_CURRENCIES
        } else {
            meta.bccCompare
        }
        val filteredComparison = compareCodes.associateWith { code ->
            filterByCutoff(rawComparison[code].orEmpty(), cutoff)
        }

        val visibleCodes = if (filters.marketMode == HistoryMarketMode.INFORMAL) {
            meta.visibleInformal
        } else {
            val active = meta.visibleOfficial.filter { it in compareCodes }.toSet()
            active.ifEmpty { compareCodes.toSet() }
        }

        val currencies = if (filters.marketMode == HistoryMarketMode.INFORMAL) {
            (HistoryUiState.MAJOR_COMPARISON_CURRENCIES + meta.knownInformal)
                .distinct()
                .ifEmpty { listOf("USD", "EUR", "MLC", "CLA", "CAD", "ZELLE", "MXN") }
        } else {
            meta.availableOfficial
        }

        val firstCup = filtered.firstOrNull()?.cup
        val lastCup = filtered.lastOrNull()?.cup
        val deltaCup = if (filtered.size >= 2 && firstCup != null && lastCup != null) {
            lastCup - firstCup
        } else null
        val deltaPercent = if (deltaCup != null && firstCup != null && firstCup > 0.0) {
            (deltaCup / firstCup) * 100.0
        } else null

        HistoryUiState(
            marketMode = filters.marketMode,
            selectedBccSegment = filters.bccSegment,
            availableBccSegments = meta.availableSegments,
            selectedCurrency = filters.currency,
            availableCurrencies = currencies,
            compareCurrencies = compareCodes,
            selectedRange = filters.range,
            chartMode = filters.chartMode,
            visibleComparisonCodes = visibleCodes,
            comparisonSeries = filteredComparison,
            points = filtered,
            minCup = filtered.minOfOrNull { it.cup },
            maxCup = filtered.maxOfOrNull { it.cup },
            avgCup = if (filtered.isNotEmpty()) filtered.map { it.cup }.average() else null,
            periodDeltaCup = deltaCup,
            periodDeltaPercent = deltaPercent
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoryUiState()
    )

    fun selectMarketMode(mode: HistoryMarketMode) {
        marketMode.value = mode
    }

    fun selectBccSegment(segment: String) {
        selectedBccSegment.value = segment
    }

    fun selectCurrency(code: String) {
        val normalized = code.trim().uppercase()
        if (marketMode.value == HistoryMarketMode.INFORMAL) {
            selectedInformalCurrency.value = normalized
        } else {
            selectedOfficialCurrency.value = normalized
        }
        chartMode.value = HistoryChartMode.SINGLE
    }

    fun selectInformalCurrencyFromHome(code: String) {
        marketMode.value = HistoryMarketMode.INFORMAL
        selectedInformalCurrency.value = code.trim().uppercase()
        chartMode.value = HistoryChartMode.SINGLE
    }

    fun selectRange(range: HistoryRange) {
        selectedRange.value = range
    }

    fun selectChartMode(mode: HistoryChartMode) {
        chartMode.value = mode
    }

    fun toggleComparisonCurrency(code: String) {
        if (marketMode.value == HistoryMarketMode.INFORMAL) {
            val current = visibleInformalComparison.value
            visibleInformalComparison.value = if (code in current) {
                if (current.size > 1) current - code else current
            } else {
                current + code
            }
        } else {
            val currentAll = uiState.value.compareCurrencies.toSet()
            val current = visibleOfficialComparison.value.filter { it in currentAll }.toSet()
                .ifEmpty { currentAll }
            visibleOfficialComparison.value = if (code in current) {
                if (current.size > 1) current - code else current
            } else {
                current + code
            }
        }
    }

    private fun filterByCutoff(
        points: List<RateHistoryPoint>,
        cutoff: Long?
    ): List<RateHistoryPoint> = if (cutoff != null) {
        points.filter { it.timestampEpochMillis >= cutoff }
    } else {
        points
    }

    private data class HistoryFilters(
        val marketMode: HistoryMarketMode,
        val bccSegment: String,
        val currency: String,
        val range: HistoryRange,
        val chartMode: HistoryChartMode
    )

    private data class HistoryMetadata(
        val knownInformal: List<String>,
        val availableOfficial: List<String>,
        val availableSegments: List<String>,
        val bccCompare: List<String>,
        val visibleInformal: Set<String>,
        val visibleOfficial: Set<String>
    )
}
