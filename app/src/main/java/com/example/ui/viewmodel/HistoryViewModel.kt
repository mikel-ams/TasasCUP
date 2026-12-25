package com.example.ui.viewmodel

import androidx.annotation.StringRes
import com.example.R
import com.example.util.HavanaTime
import java.time.Instant
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.remote.parser.BccRatesParser
import com.example.data.repository.RatesRepository
import com.example.domain.model.AlertCurrencies
import com.example.domain.model.RateHistoryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class HistoryMarketMode {
    INFORMAL,
    OFFICIAL_BCC
}

enum class HistoryRange(val days: Long?) {
    SEVEN_DAYS(7L),
    THIRTY_DAYS(30L),
    NINETY_DAYS(90L),
    ONE_YEAR(365L),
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
    val periodDeltaPercent: Double? = null,
    val availableHistoryDays: Int? = null,
    val requestedHistoryDays: Int? = null,
    val isIncompleteHistory: Boolean = false,
    val isLoadingRange: Boolean = false,
    @StringRes val rangeErrorMessage: Int? = null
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
    private val activeRangeSyncCount = MutableStateFlow(0)
    private val rangeErrorMessage = MutableStateFlow<Int?>(null)
    private val inFlightRangeDays = mutableSetOf<Int>()

    init {
        viewModelScope.launch {
            selectedInformalCurrency.value = AlertCurrencies.normalizeCode(
                preferencesStore.preferencesFlow.first().primaryCurrency
            )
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

    private val effectiveInformalCurrenciesFlow = knownInformalCurrenciesFlow.map { known ->
        val preferredOrder = listOf(
            "USD", "EUR", "MLC", "CLA", "CAD", "ZELLE",
            "MXN", "GBP", "CHF", "BRL", "RUB", "INR", "TRX", "USDT"
        )
        val ordered = (preferredOrder.filter { it in known } + known).distinct()
        ordered.ifEmpty { listOf("USD", "EUR", "MLC", "CLA", "CAD", "ZELLE", "MXN") }
    }

    private val effectiveOfficialCurrenciesFlow = knownOfficialCurrenciesFlow.map { known ->
        val ordered = (listOf("USD", "EUR", "CAD", "GBP", "MXN")
            .filter { it in known } + known)
            .distinct()
        ordered.ifEmpty { HistoryUiState.DEFAULT_BCC_CURRENCIES }
    }

    private val effectiveSingleCurrencyFlow = combine(
        marketMode,
        selectedInformalCurrency,
        selectedOfficialCurrency,
        effectiveInformalCurrenciesFlow,
        effectiveOfficialCurrenciesFlow
    ) { mode, informalCode, officialCode, availableInformal, availableOfficial ->
        if (mode == HistoryMarketMode.INFORMAL) {
            if (informalCode in availableInformal) informalCode else availableInformal.first()
        } else {
            if (officialCode in availableOfficial) officialCode else availableOfficial.first()
        }
    }

    private fun rangeStart(range: HistoryRange): Long =
        range.days?.let { days ->
            val today = HavanaTime.localDateFor(Instant.now())
            HavanaTime.localDateTimeToInstant(today.minusDays(days - 1).atStartOfDay()).toEpochMilli()
        } ?: Long.MIN_VALUE

    private val singleHistoryFlow = combine(
        marketMode, effectiveSingleCurrencyFlow, effectiveBccSegmentFlow, selectedRange, chartMode
    ) { mode, code, segment, range, modeChart ->
        HistoryFilters(mode, segment, code, range, modeChart)
    }.flatMapLatest { filters ->
        val (mode, segment, code, range, modeChart) = filters
        val since = rangeStart(range)
        val flow = when {
            modeChart != HistoryChartMode.SINGLE -> flowOf(emptyList())
            mode == HistoryMarketMode.INFORMAL -> repository.observeHistoryForCurrency(code, since)
            else -> repository.observeOfficialHistoryForCurrency(code, segment, since)
        }
        flow.map { points -> TaggedSingleHistory(mode, code, segment, range, points) }
    }

    private val comparisonHistoryFlow = combine(
        marketMode, effectiveBccSegmentFlow, effectiveInformalCurrenciesFlow,
        effectiveOfficialCurrenciesFlow, combine(selectedRange, chartMode) { range, mode -> range to mode }
    ) { mode, segment, informalCodes, officialCodes, selection ->
        Triple(mode, segment, if (mode == HistoryMarketMode.INFORMAL) informalCodes else officialCodes) to selection
    }.flatMapLatest { (query, selection) ->
        val (mode, segment, codes) = query
        val (range, modeChart) = selection
        val since = rangeStart(range)
        val flow = when {
            modeChart != HistoryChartMode.COMPARE_MAJOR -> flowOf(emptyMap())
            mode == HistoryMarketMode.INFORMAL -> repository.observeMultiCurrencyHistory(codes, since)
            else -> repository.observeOfficialMultiCurrencyHistory(codes, segment, since)
        }
        flow.map { series -> TaggedComparisonHistory(mode, segment, range, series) }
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
        effectiveInformalCurrenciesFlow,
        effectiveOfficialCurrenciesFlow,
        knownOfficialSegmentsFlow,
        visibleInformalComparison,
        visibleOfficialComparison
    ) { availableInformal, availableOfficial, availableSegments, visInformal, visOfficial ->
        HistoryMetadata(
            availableInformal = availableInformal,
            availableOfficial = availableOfficial,
            availableSegments = availableSegments,
            visibleInformal = visInformal,
            visibleOfficial = visOfficial
        )
    }

    private val workerHistoryMetaFlow = combine(
        preferencesStore.preferencesFlow,
        activeRangeSyncCount,
        rangeErrorMessage
    ) { prefs, activeCount, error ->
        WorkerHistoryMetaState(
            availableDays = prefs.workerAvailableHistoryDays,
            requestedDays = prefs.workerRequestedHistoryDays,
            isLoading = activeCount > 0,
            errorMessage = error
        )
    }

    val uiState: StateFlow<HistoryUiState> = combine(
        filtersFlow,
        metadataFlow,
        singleHistoryFlow,
        comparisonHistoryFlow,
        workerHistoryMetaFlow
    ) { filters, meta, taggedSingle, taggedComparison, workerHistoryMeta ->
        val now = Instant.now()
        val today = HavanaTime.localDateFor(now)
        val cutoff = filters.range.days?.let { days ->
            HavanaTime.localDateTimeToInstant(today.minusDays(days - 1).atStartOfDay()).toEpochMilli()
        }
        val rawPoints = if (
            taggedSingle.mode == filters.marketMode &&
            taggedSingle.code == filters.currency &&
            taggedSingle.range == filters.range &&
            (filters.marketMode == HistoryMarketMode.INFORMAL || taggedSingle.segment == filters.bccSegment)
        ) {
            taggedSingle.points
        } else {
            emptyList()
        }
        val filtered = filterByCutoff(rawPoints, cutoff)

        val compareCodes = if (filters.marketMode == HistoryMarketMode.INFORMAL) {
            meta.availableInformal
        } else {
            meta.availableOfficial
        }
        val rawComparison = if (
            taggedComparison.mode == filters.marketMode &&
            taggedComparison.range == filters.range &&
            (filters.marketMode == HistoryMarketMode.INFORMAL || taggedComparison.segment == filters.bccSegment)
        ) {
            taggedComparison.series
        } else {
            emptyMap()
        }
        val filteredComparison = compareCodes.associateWith { code ->
            filterByCutoff(rawComparison[code].orEmpty(), cutoff)
        }

        val visibleCodes = if (filters.marketMode == HistoryMarketMode.INFORMAL) {
            val active = meta.visibleInformal.filter { it in compareCodes }.toSet()
            active.ifEmpty { compareCodes.take(3).toSet() }
        } else {
            val active = meta.visibleOfficial.filter { it in compareCodes }.toSet()
            active.ifEmpty { compareCodes.take(3).toSet() }
        }

        val currencies = compareCodes

        val firstCup = filtered.firstOrNull()?.cup
        val lastCup = filtered.lastOrNull()?.cup
        val deltaCup = if (filtered.size >= 2 && firstCup != null && lastCup != null) {
            (lastCup - firstCup).takeIf { it.isFinite() }
        } else null
        val deltaPercent = if (deltaCup != null && firstCup != null && firstCup > 0.0) {
            ((deltaCup / firstCup) * 100.0).takeIf { it.isFinite() }
        } else null

        val requestedDays = filters.range.days?.toInt()
        val availableDays = if (filters.marketMode == HistoryMarketMode.INFORMAL && requestedDays != null) {
            val series = if (filters.chartMode == HistoryChartMode.SINGLE) listOf(filtered)
                else visibleCodes.map { filteredComparison[it].orEmpty() }
            series.minOfOrNull { coveredHistoryDays(it, cutoff!!, now.toEpochMilli()) } ?: 0
        } else workerHistoryMeta.availableDays
        val isIncomplete = filters.marketMode == HistoryMarketMode.INFORMAL &&
            requestedDays != null && availableDays != null && availableDays < requestedDays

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
            avgCup = if (filtered.isNotEmpty()) filtered.sumOf { it.cup } / filtered.size else null,
            periodDeltaCup = deltaCup,
            periodDeltaPercent = deltaPercent,
            availableHistoryDays = availableDays,
            requestedHistoryDays = requestedDays,
            isIncompleteHistory = isIncomplete,
            isLoadingRange = workerHistoryMeta.isLoading,
            rangeErrorMessage = workerHistoryMeta.errorMessage.takeIf { filters.marketMode == HistoryMarketMode.INFORMAL }
        )
    }.flowOn(Dispatchers.Default).buffer(0).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0),
        initialValue = HistoryUiState()
    )

    fun selectMarketMode(mode: HistoryMarketMode) {
        marketMode.value = mode
        rangeErrorMessage.value = null
    }

    fun selectBccSegment(segment: String) {
        selectedBccSegment.value = segment
    }

    fun selectCurrency(code: String) {
        val normalized = AlertCurrencies.normalizeCode(code)
        if (marketMode.value == HistoryMarketMode.INFORMAL) {
            selectedInformalCurrency.value = normalized
        } else {
            selectedOfficialCurrency.value = normalized
        }
        chartMode.value = HistoryChartMode.SINGLE
    }

    fun selectInformalCurrencyFromHome(code: String) {
        marketMode.value = HistoryMarketMode.INFORMAL
        selectedInformalCurrency.value = AlertCurrencies.normalizeCode(code)
        chartMode.value = HistoryChartMode.SINGLE
    }

    fun selectRange(range: HistoryRange) {
        selectedRange.value = range
        rangeErrorMessage.value = null
        val days = range.days?.toInt() ?: return
        if (marketMode.value == HistoryMarketMode.INFORMAL && days >= 90 &&
            days !in inFlightRangeDays &&
            !(uiState.value.selectedRange == range && uiState.value.marketMode == HistoryMarketMode.INFORMAL &&
                uiState.value.availableHistoryDays == days && !uiState.value.isIncompleteHistory)
        ) {
            inFlightRangeDays.add(days)
            activeRangeSyncCount.update { it + 1 }
            viewModelScope.launch {
                try {
                    val result = repository.syncHistoryForRange(days)
                    if (result.isFailure && selectedRange.value == range && marketMode.value == HistoryMarketMode.INFORMAL) {
                        rangeErrorMessage.value = R.string.history_range_load_error
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    if (selectedRange.value == range && marketMode.value == HistoryMarketMode.INFORMAL) rangeErrorMessage.value = R.string.history_range_load_error
                } finally {
                    inFlightRangeDays.remove(days)
                    activeRangeSyncCount.update { (it - 1).coerceAtLeast(0) }
                }
            }
        }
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
        val availableInformal: List<String>,
        val availableOfficial: List<String>,
        val availableSegments: List<String>,
        val visibleInformal: Set<String>,
        val visibleOfficial: Set<String>
    )

    private data class TaggedSingleHistory(
        val mode: HistoryMarketMode,
        val code: String,
        val segment: String,
        val range: HistoryRange,
        val points: List<RateHistoryPoint>
    )

    private data class TaggedComparisonHistory(
        val mode: HistoryMarketMode,
        val segment: String,
        val range: HistoryRange,
        val series: Map<String, List<RateHistoryPoint>>
    )

    private data class WorkerHistoryMetaState(
        val availableDays: Int?,
        val requestedDays: Int?,
        val isLoading: Boolean,
        val errorMessage: Int?
    )
}

/** Count actual covered Havana calendar days, not the global count declared by the server. */
internal fun coveredHistoryDays(points: List<RateHistoryPoint>, startMillis: Long, endMillis: Long): Int =
    points.asSequence().filter { it.timestampEpochMillis in startMillis..endMillis }
        .map { HavanaTime.localDateFor(Instant.ofEpochMilli(it.timestampEpochMillis)) }.distinct().count()
