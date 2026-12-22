package com.example.data.repository

import com.example.data.local.db.BankRateEntity
import com.example.data.local.db.OfficialHistoryEntity
import com.example.data.local.db.RateEntryEntity
import com.example.data.local.db.RateSnapshotEntity
import com.example.data.local.db.SnapshotWithRates
import com.example.data.local.db.TasasDao
import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.remote.parser.BccRatesParser
import com.example.data.remote.source.BccRatesDataSource
import com.example.data.remote.source.CubaDivisasDataSource
import com.example.data.remote.source.TasasCupApiDataSource
import com.example.data.remote.source.WorkerFormalPayload
import com.example.domain.model.ApiDataStatus
import com.example.domain.model.BankRate
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.OfficialHistoryPoint
import com.example.domain.model.RateEntry
import com.example.domain.model.RateHistoryPoint
import com.example.domain.model.RatesDataSource
import com.example.domain.model.WebSnapshot
import com.example.notifications.NoOpRateAlertNotifier
import com.example.notifications.RateAlertEvaluator
import com.example.notifications.RateAlertNotifier
import com.example.util.HavanaTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.round

interface WidgetUpdater {
    suspend fun updateAllWidgets()
}

data class RatesBundle(
    val informal: List<RateEntry>,
    val formal: List<BankRate>,
    val informalSource: DataSourceType,
    val informalTimestamp: ZonedDateTime?,
    val formalTimestamp: ZonedDateTime?,
    val isInformalApproximate: Boolean,
    val isFormalApproximate: Boolean,
    val lastFetchedAt: ZonedDateTime? = null,
    val apiStatus: ApiDataStatus = ApiDataStatus.OK,
    val isStale: Boolean = false,
    val isDegraded: Boolean = false,
    val workerLastError: String? = null,
    val availableHistoryDays: Int? = null,
    val requestedHistoryDays: Int? = null
)

sealed interface SyncResult {
    data class Updated(
        val source: DataSourceType,
        val usedFallback: Boolean = false,
        val apiStatus: ApiDataStatus = ApiDataStatus.OK,
        val isStale: Boolean = false
    ) : SyncResult

    data object UpToDate : SyncResult
    data class Failure(val message: String, val hasCachedData: Boolean) : SyncResult
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class RatesRepository(
    private val dao: TasasDao,
    private val preferencesStore: UserPreferencesStore,
    private val apiDataSource: TasasCupApiDataSource,
    private val cubaDivisasFallback: RatesDataSource,
    private val bccDataSource: RatesDataSource?,
    private val widgetUpdater: WidgetUpdater,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val rateAlertNotifier: RateAlertNotifier = NoOpRateAlertNotifier
) {
    @Inject
    constructor(
        dao: TasasDao,
        preferencesStore: UserPreferencesStore,
        apiDataSource: TasasCupApiDataSource,
        cubaDivisasDataSource: CubaDivisasDataSource,
        bccDataSource: BccRatesDataSource,
        widgetUpdater: WidgetUpdater,
        rateAlertNotifier: RateAlertNotifier
    ) : this(
        dao = dao,
        preferencesStore = preferencesStore,
        apiDataSource = apiDataSource,
        cubaDivisasFallback = cubaDivisasDataSource,
        bccDataSource = bccDataSource,
        widgetUpdater = widgetUpdater,
        rateAlertNotifier = rateAlertNotifier
    )

    private val syncMutex = Mutex()
    private val historyMutex = Mutex()
    private val persistenceMutex = Mutex()

    fun observeLatestRates(): Flow<RatesBundle?> {
        val recentEntriesFlow = dao.observeLatestInformalSnapshot().flatMapLatest { informalSnap ->
            val windowEnd = informalSnap?.snapshot?.informalTimestampEpochMillis ?: clockMillis()
            val windowStart = (windowEnd - HISTORICAL_RANGE_DAYS * MILLIS_PER_DAY).coerceAtLeast(0L)
            if (informalSnap == null) {
                flowOf(emptyList())
            } else {
                dao.observeRecentEntries(windowStart).map { entries ->
                    entries.filter { it.timestampEpochMillis in windowStart..windowEnd }
                }
            }
        }

        return combine(
            dao.observeLatestInformalSnapshot(),
            dao.observeLatestFormalSnapshot(),
            recentEntriesFlow,
            preferencesStore.preferencesFlow
        ) { informalSnap, formalSnap, recentEntries, prefs ->
            if (informalSnap == null && formalSnap == null) return@combine null

            val rangesByCode = recentEntries.groupBy { it.code }.mapValues { (_, list) ->
                if (list.size < 2) {
                    null
                } else {
                    val min = list.minOf { it.cup }
                    val max = list.maxOf { it.cup }
                    if (max > min) min to max else null
                }
            }

            val informalList = informalSnap?.informalRates.orEmpty().map { entity ->
                val historicalRange = rangesByCode[entity.code]
                val instant = Instant.ofEpochMilli(entity.timestampEpochMillis)
                RateEntry(
                    code = entity.code,
                    name = entity.name,
                    cup = entity.cup,
                    delta24h = entity.delta24h,
                    timestamp = instant.atZone(HavanaTime.displayZoneFor(instant)),
                    source = entity.source,
                    historicalMinCup = historicalRange?.first,
                    historicalMaxCup = historicalRange?.second,
                    historicalRangeDays = HISTORICAL_RANGE_DAYS,
                    isApproximateTimestamp = entity.isApproximateTimestamp
                )
            }

            val formalList = formalSnap?.formalRates.orEmpty()
                .map { entity ->
                    val instant = Instant.ofEpochMilli(entity.timestampEpochMillis)
                    BankRate(
                        entity = entity.entity,
                        currency = entity.currency,
                        buy = entity.buy,
                        buyDelta = entity.buyDelta,
                        sell = entity.sell,
                        sellDelta = entity.sellDelta,
                        timestamp = instant.atZone(HavanaTime.displayZoneFor(instant)),
                        isApproximateTimestamp = entity.isApproximateTimestamp
                    )
                }
                .sortedWith(
                    compareBy<BankRate> { formalEntityOrder(it.entity) }
                        .thenBy { it.entity }
                        .thenBy { currencyPriorityOrder(it.currency) }
                        .thenBy { it.currency }
                )

            val informalTs = informalSnap?.snapshot?.informalTimestampEpochMillis?.let {
                val instant = Instant.ofEpochMilli(it)
                instant.atZone(HavanaTime.displayZoneFor(instant))
            }
            val formalTs = formalSnap?.snapshot?.formalTimestampEpochMillis?.let {
                val instant = Instant.ofEpochMilli(it)
                instant.atZone(HavanaTime.displayZoneFor(instant))
            }
            val latestFetchedMillis = listOfNotNull(
                informalSnap?.snapshot?.fetchedAtEpochMillis,
                formalSnap?.snapshot?.fetchedAtEpochMillis,
                prefs.workerLastSuccessfulFetchMillis,
                prefs.lastSyncAttemptEpochMillis
            ).maxOrNull()
            val lastFetchedAt = latestFetchedMillis?.let {
                val instant = Instant.ofEpochMilli(it)
                instant.atZone(HavanaTime.displayZoneFor(instant))
            }
            val informalSource = informalSnap?.snapshot?.source?.let(DataSourceType::fromId)
                ?: DataSourceType.CACHE
            val freshness = RatesFreshnessPolicy.evaluate(
                source = informalSource,
                publicationTimestampMillis = informalSnap?.snapshot?.informalTimestampEpochMillis,
                nowMillis = clockMillis(),
                apiStatus = prefs.workerStatus,
                apiReportedStale = prefs.workerStale,
                isApproximate = informalSnap?.snapshot?.isInformalApproximate ?: false
            )

            RatesBundle(
                informal = informalList,
                formal = formalList,
                informalSource = informalSource,
                informalTimestamp = informalTs,
                formalTimestamp = formalTs,
                isInformalApproximate = informalSnap?.snapshot?.isInformalApproximate ?: false,
                isFormalApproximate = formalSnap?.snapshot?.isFormalApproximate ?: false,
                lastFetchedAt = lastFetchedAt,
                apiStatus = prefs.workerStatus,
                isStale = prefs.workerStale ||
                    prefs.workerStatus == ApiDataStatus.STALE ||
                    freshness.isStale,
                isDegraded = prefs.workerStatus == ApiDataStatus.DEGRADED,
                workerLastError = prefs.workerLastError,
                availableHistoryDays = prefs.workerAvailableHistoryDays,
                requestedHistoryDays = prefs.workerRequestedHistoryDays
            )
        }
    }

    fun observeHistoryForCurrency(code: String): Flow<List<RateHistoryPoint>> =
        dao.observeHistoryForCurrency(code).map { list ->
            list.map { entity ->
                RateHistoryPoint(
                    code = entity.code,
                    cup = entity.cup,
                    delta24h = entity.delta24h,
                    timestampEpochMillis = entity.timestampEpochMillis,
                    source = entity.source
                )
            }
        }

    fun observeMultiCurrencyHistory(codes: List<String>): Flow<Map<String, List<RateHistoryPoint>>> {
        if (codes.isEmpty()) return flowOf(emptyMap())
        val normalized = codes.map { it.uppercase() }.distinct()
        return dao.observeHistoryForCurrencies(normalized).map { entries ->
            val grouped = entries.groupBy { it.code.uppercase() }
            normalized.associateWith { code ->
                grouped[code].orEmpty().map { entity ->
                    RateHistoryPoint(
                        code = entity.code,
                        cup = entity.cup,
                        delta24h = entity.delta24h,
                        timestampEpochMillis = entity.timestampEpochMillis,
                        source = entity.source
                    )
                }
            }
        }
    }

    fun observeKnownCurrencyCodes(): Flow<List<String>> = dao.observeKnownCurrencyCodes()

    fun observeOfficialHistoryForCurrency(
        currency: String,
        segment: String
    ): Flow<List<RateHistoryPoint>> =
        dao.observeOfficialHistoryForCurrency(currency.uppercase(), segment).map { list ->
            list.map { entity ->
                RateHistoryPoint(
                    code = entity.currency,
                    cup = entity.cup,
                    delta24h = null,
                    timestampEpochMillis = entity.timestampEpochMillis,
                    source = entity.source
                )
            }
        }

    fun observeOfficialMultiCurrencyHistory(
        currencies: List<String>,
        segment: String
    ): Flow<Map<String, List<RateHistoryPoint>>> {
        if (currencies.isEmpty()) return flowOf(emptyMap())
        val normalized = currencies.map { it.uppercase() }.distinct()
        return dao.observeOfficialHistoryForCurrencies(normalized, segment).map { entries ->
            val grouped = entries.groupBy { it.currency.uppercase() }
            normalized.associateWith { code ->
                grouped[code].orEmpty().map { entity ->
                    RateHistoryPoint(
                        code = entity.currency,
                        cup = entity.cup,
                        delta24h = null,
                        timestampEpochMillis = entity.timestampEpochMillis,
                        source = entity.source
                    )
                }
            }
        }
    }

    fun observeKnownOfficialCurrencies(): Flow<List<String>> = dao.observeKnownOfficialCurrencies()

    fun observeKnownOfficialSegments(): Flow<List<String>> = dao.observeKnownOfficialSegments()

    suspend fun syncRates(forceRefresh: Boolean = false): SyncResult = syncMutex.withLock {
        val now = clockMillis()
        val prefs = preferencesStore.getPreferencesOnce()
        val latestInformalSnap = dao.getLatestInformalSnapshotOnce()
        val hasCached = latestInformalSnap != null

        // Respetar el intervalo de actualización del servidor en sincronizaciones automáticas
        if (!forceRefresh && hasCached) {
            val lastSuccess = prefs.workerLastSuccessfulFetchMillis
            val refreshMs = prefs.workerRefreshIntervalSeconds.coerceAtLeast(60).toLong() * 1_000L
            if (lastSuccess != null && now - lastSuccess in 0L until refreshMs && !prefs.workerStale) {
                return@withLock SyncResult.UpToDate
            }
        }

        // 1. Intentar primero la fuente principal informal (sin bloquear por fuentes secundarias)
        val historyCooldownExpired = prefs.workerLastHistorySyncMillis == null ||
            (now - prefs.workerLastHistorySyncMillis) >= HISTORY_SYNC_COOLDOWN_MILLIS
        val shouldFetchHistory = historyCooldownExpired || !hasSufficientInformalHistory(now)

        val primaryResult = runSuspendCatching {
            apiDataSource.fetchRatesAndHistory(
                includeHistory = shouldFetchHistory,
                historyDays = TasasCupApiDataSource.DEFAULT_HISTORY_DAYS,
                forceRefresh = forceRefresh
            )
        }

        // 2. Obtener fuentes secundarias (formal API y BCC) en paralelo y aisladas
        val (workerFormal, bccState) = coroutineScope {
            val formalDeferred = async {
                runSuspendCatching {
                    apiDataSource.fetchFormal(forceRefresh = forceRefresh)
                }.getOrNull()
            }
            val bccDeferred = async {
                if (prefs.includeBccOfficial && bccDataSource != null) {
                    fetchBccOutcome(forceRefresh = forceRefresh)
                } else {
                    BccFetchState.Skipped
                }
            }
            formalDeferred.await() to bccDeferred.await()
        }

        if (primaryResult.isSuccess) {
            val result = primaryResult.getOrThrow()
            val (sanitizedInstant, wasFuture) = RatesFreshnessPolicy.sanitizePublicationInstant(
                candidateMillis = result.snapshot.informalTimestamp.toInstant().toEpochMilli(),
                nowMillis = clockMillis()
            )
            val sanitizedTs = sanitizedInstant.atZone(HavanaTime.displayZoneFor(sanitizedInstant))
            val enrichedInformal = enrichMissingDeltasFromRoom(
                incoming = result.snapshot.informal,
                referenceTimestamp = sanitizedTs
            )
            val baseSnapshot = result.snapshot.copy(
                informal = enrichedInformal,
                informalTimestamp = sanitizedTs,
                isInformalApproximate = result.snapshot.isInformalApproximate || wasFuture,
                formal = workerFormal?.rates.orEmpty(),
                formalTimestamp = workerFormal?.timestamp,
                isFormalApproximate = workerFormal?.isApproximate ?: false
            )
            val merged = mergeFormalAndBccIntoSnapshot(baseSnapshot, bccState)
            val persistResult = runSuspendCatching { saveSnapshotWithBackfill(merged) }
            if (persistResult.isFailure) {
                return@withLock SyncResult.Failure(
                    message = "Error al guardar los datos locales",
                    hasCachedData = hasCached
                )
            }
            val changed = persistResult.getOrThrow()
            val saveNow = clockMillis()
            val effectiveFreshness = RatesFreshnessPolicy.evaluate(
                source = DataSourceType.API,
                publicationTimestampMillis = sanitizedTs.toInstant().toEpochMilli(),
                nowMillis = saveNow,
                apiStatus = result.meta.status,
                apiReportedStale = result.meta.stale,
                isApproximate = merged.isInformalApproximate
            )
            preferencesStore.updateWorkerMetadata(
                status = result.meta.status,
                stale = result.meta.stale,
                lastError = result.meta.lastError,
                lastSuccessfulFetchMillis = result.meta.lastSuccessfulFetchMillis ?: saveNow,
                refreshIntervalSeconds = result.meta.refreshIntervalSeconds,
                attemptMillis = saveNow,
                historySyncMillis = if (result.historyPayload != null) saveNow else null,
                availableHistoryDays = result.meta.availableHistoryDays,
                requestedHistoryDays = result.meta.requestedHistoryDays
            )
            if (bccState is BccFetchState.Success) {
                preferencesStore.updateBccCacheHeaders(
                    etag = bccState.outcome.etag,
                    lastModified = bccState.outcome.lastModified,
                    attemptMillis = saveNow
                )
            }
            evaluateAndNotifyAlertsSafely(
                informalRates = merged.informal,
                publicationTimestampMillis = sanitizedTs.toInstant().toEpochMilli(),
                isStale = result.meta.stale || effectiveFreshness.isStale
            )
            if (changed) {
                updateWidgetsSafely()
            }
            return@withLock if (changed) {
                SyncResult.Updated(
                    source = DataSourceType.API,
                    usedFallback = false,
                    apiStatus = result.meta.status,
                    isStale = result.meta.stale
                )
            } else {
                SyncResult.UpToDate
            }
        }

        // 3. Respaldo interno silencioso cuando la fuente principal falla (nunca nombrado en UI)
        val fallbackOutcome = runSuspendCatching {
            cubaDivisasFallback.fetchLatest(forceRefresh = true)
        }
        if (fallbackOutcome.isSuccess) {
            when (val outcome = fallbackOutcome.getOrThrow()) {
                is FetchOutcome.Success -> {
                    val saveNowBeforePersist = clockMillis()
                    val (sanitizedInstant, wasFuture) = RatesFreshnessPolicy.sanitizePublicationInstant(
                        candidateMillis = outcome.snapshot.informalTimestamp.toInstant().toEpochMilli(),
                        nowMillis = saveNowBeforePersist
                    )
                    val sanitizedTs = sanitizedInstant.atZone(HavanaTime.displayZoneFor(sanitizedInstant))
                    val sanitizedSnapshot = outcome.snapshot.copy(
                        informalTimestamp = sanitizedTs,
                        isInformalApproximate = outcome.snapshot.isInformalApproximate || wasFuture
                    )
                    val baseFallback = if (sanitizedSnapshot.formal.isEmpty() && workerFormal != null) {
                        sanitizedSnapshot.copy(
                            formal = workerFormal.rates,
                            formalTimestamp = workerFormal.timestamp,
                            isFormalApproximate = workerFormal.isApproximate
                        )
                    } else {
                        sanitizedSnapshot
                    }
                    val merged = mergeFormalAndBccIntoSnapshot(baseFallback, bccState)
                    val persistResult = runSuspendCatching { saveSnapshotWithBackfill(merged) }
                    if (persistResult.isFailure) {
                        return@withLock SyncResult.Failure(
                            message = "Error al guardar los datos locales",
                            hasCachedData = hasCached
                        )
                    }
                    val changed = persistResult.getOrThrow()
                    val saveNow = clockMillis()
                    val fallbackFreshness = RatesFreshnessPolicy.evaluate(
                        source = DataSourceType.CUBADIVISAS,
                        publicationTimestampMillis = sanitizedTs.toInstant().toEpochMilli(),
                        nowMillis = saveNow,
                        apiStatus = ApiDataStatus.DEGRADED,
                        apiReportedStale = false,
                        isApproximate = merged.isInformalApproximate
                    )
                    preferencesStore.updateCubaDivisasCacheHeaders(
                        etag = outcome.etag,
                        lastModified = outcome.lastModified,
                        attemptMillis = saveNow
                    )
                    preferencesStore.updateWorkerMetadata(
                        status = ApiDataStatus.DEGRADED,
                        stale = fallbackFreshness.isStale,
                        lastError = "primary_unavailable",
                        lastSuccessfulFetchMillis = null,
                        refreshIntervalSeconds = null,
                        attemptMillis = saveNow
                    )
                    if (bccState is BccFetchState.Success) {
                        preferencesStore.updateBccCacheHeaders(
                            etag = bccState.outcome.etag,
                            lastModified = bccState.outcome.lastModified,
                            attemptMillis = saveNow
                        )
                    }
                    evaluateAndNotifyAlertsSafely(
                        informalRates = merged.informal,
                        publicationTimestampMillis = sanitizedTs.toInstant().toEpochMilli(),
                        isStale = fallbackFreshness.isStale
                    )
                    if (changed) {
                        updateWidgetsSafely()
                    }
                    return@withLock if (changed) {
                        SyncResult.Updated(
                            source = DataSourceType.CUBADIVISAS,
                            usedFallback = true,
                            apiStatus = ApiDataStatus.DEGRADED,
                            isStale = fallbackFreshness.isStale
                        )
                    } else {
                        SyncResult.UpToDate
                    }
                }
                is FetchOutcome.NotModified -> {
                    preferencesStore.recordSyncAttempt(clockMillis())
                    return@withLock SyncResult.UpToDate
                }
            }
        }

        // 4. Si solo llegaron datos formales/BCC aunque lo informal falló, conservar y guardar lo formal
        if (workerFormal != null || bccState is BccFetchState.Success) {
            val savedFormal = runSuspendCatching {
                persistFormalOnly(workerFormal, bccState)
            }
            if (savedFormal.isSuccess && bccState is BccFetchState.Success) {
                preferencesStore.updateBccCacheHeaders(
                    etag = bccState.outcome.etag,
                    lastModified = bccState.outcome.lastModified,
                    attemptMillis = clockMillis()
                )
            }
        }

        val failNow = clockMillis()
        preferencesStore.updateWorkerMetadata(
            status = if (hasCached) ApiDataStatus.STALE else ApiDataStatus.UNAVAILABLE,
            stale = hasCached,
            lastError = "network_unavailable",
            lastSuccessfulFetchMillis = null,
            refreshIntervalSeconds = null,
            attemptMillis = failNow
        )

        return@withLock SyncResult.Failure(
            message = "No se pudo actualizar con la fuente principal. Consultar fuente alternativa.",
            hasCachedData = hasCached
        )
    }

    /**
     * Descarga bajo demanda un rango histórico mayor (90 o 365 días) sin duplicar observaciones
     * ya guardadas en Room.
     */
    suspend fun syncHistoryForRange(days: Int): Result<Unit> = historyMutex.withLock {
        val targetDays = TasasCupApiDataSource.normalizeHistoryDays(days)
        val result = runSuspendCatching {
            apiDataSource.fetchHistory(days = targetDays, forceRefresh = false)
        }
        if (result.isFailure) {
            return@withLock Result.failure(result.exceptionOrNull()!!)
        }
        val payload = result.getOrThrow()
        val refTs = dao.getLatestInformalSnapshotOnce()?.snapshot?.informalTimestampEpochMillis?.let {
            Instant.ofEpochMilli(it).atZone(HavanaTime.ZONE_ID)
        } ?: ZonedDateTime.now(HavanaTime.ZONE_ID)

        val saveResult = runSuspendCatching {
            saveInformalHistoryBackfill(
                points = payload.entries,
                currentInformalTimestamp = refTs
            )
        }
        if (saveResult.isFailure) {
            return@withLock Result.failure(saveResult.exceptionOrNull()!!)
        }
        preferencesStore.updateWorkerHistoryMetadata(
            historySyncMillis = clockMillis(),
            requestedDays = payload.requestedDays,
            availableDays = payload.availableDays
        )
        Result.success(Unit)
    }

    private suspend fun hasSufficientInformalHistory(nowMillis: Long): Boolean {
        val cutoff = (nowMillis - 7L * MILLIS_PER_DAY).coerceAtLeast(0L)
        val recent = dao.getRecentEntriesOnce(cutoff)
        val distinctDays = recent.map {
            Instant.ofEpochMilli(it.timestampEpochMillis).atZone(HavanaTime.ZONE_ID).toLocalDate()
        }.distinct().size
        return distinctDays >= 2
    }

    private suspend fun enrichMissingDeltasFromRoom(
        incoming: List<RateEntry>,
        referenceTimestamp: ZonedDateTime
    ): List<RateEntry> {
        if (incoming.none { it.delta24h == null }) return incoming
        val prevDay = referenceTimestamp.withZoneSameInstant(HavanaTime.ZONE_ID).toLocalDate().minusDays(1)
        val startMillis = prevDay.minusDays(1).atStartOfDay(HavanaTime.ZONE_ID).toInstant().toEpochMilli()
        val endMillis = prevDay.plusDays(2).atStartOfDay(HavanaTime.ZONE_ID).toInstant().toEpochMilli()
        val prevByCode = dao.getRecentEntriesOnce(startMillis)
            .filter { entity ->
                entity.timestampEpochMillis in startMillis until endMillis &&
                    entity.cup.isFinite() &&
                    entity.cup > 0.0 &&
                    Instant.ofEpochMilli(entity.timestampEpochMillis)
                        .atZone(HavanaTime.ZONE_ID)
                        .toLocalDate() == prevDay
            }
            .associateBy({ it.code.uppercase() }, { it.cup })

        if (prevByCode.isEmpty()) return incoming
        return incoming.map { entry ->
            if (entry.delta24h != null) {
                entry
            } else {
                val prev = prevByCode[entry.code.uppercase()]
                if (prev != null && prev.isFinite() && prev > 0.0) {
                    entry.copy(delta24h = entry.cup - prev)
                } else {
                    entry
                }
            }
        }
    }

    private sealed interface BccFetchState {
        data object Skipped : BccFetchState
        data object NotModified : BccFetchState
        data class Success(val outcome: FetchOutcome.Success) : BccFetchState
        data class Failed(val error: Throwable) : BccFetchState
    }

    private suspend fun fetchBccOutcome(forceRefresh: Boolean): BccFetchState {
        val source = bccDataSource ?: return BccFetchState.Skipped
        val initial = runSuspendCatching { source.fetchLatest(forceRefresh = forceRefresh) }
        if (initial.isFailure) {
            return BccFetchState.Failed(initial.exceptionOrNull()!!)
        }
        return when (val outcome = initial.getOrThrow()) {
            is FetchOutcome.Success -> BccFetchState.Success(outcome)
            is FetchOutcome.NotModified -> {
                if (hasCompatibleBccCache()) {
                    BccFetchState.NotModified
                } else if (!forceRefresh) {
                    preferencesStore.clearBccCacheHeaders()
                    val retry = runSuspendCatching { source.fetchLatest(forceRefresh = true) }
                    if (retry.isSuccess) {
                        when (val retryOutcome = retry.getOrThrow()) {
                            is FetchOutcome.Success -> BccFetchState.Success(retryOutcome)
                            is FetchOutcome.NotModified -> BccFetchState.NotModified
                        }
                    } else {
                        BccFetchState.Failed(retry.exceptionOrNull()!!)
                    }
                } else {
                    BccFetchState.NotModified
                }
            }
        }
    }

    private suspend fun hasCompatibleBccCache(): Boolean {
        val latestFormal = dao.getLatestFormalSnapshotOnce() ?: return false
        return latestFormal.formalRates.count {
            it.entity.startsWith(BccRatesParser.BCC_ENTITY_PREFIX)
        } >= 2
    }

    private suspend fun mergeFormalAndBccIntoSnapshot(
        informalSnapshot: WebSnapshot,
        bccState: BccFetchState
    ): WebSnapshot {
        if (bccState is BccFetchState.Skipped) return informalSnapshot

        val bccSnapshot = (bccState as? BccFetchState.Success)?.outcome?.snapshot
        val existingFormalSnap = dao.getLatestFormalSnapshotOnce()
        val existingFormal = existingFormalSnap?.formalRates.orEmpty()

        val bccRates = if (bccSnapshot != null) {
            bccSnapshot.formal
        } else {
            if (informalSnapshot.formal.isEmpty()) {
                return informalSnapshot
            }
            existingFormal
                .filter { it.entity.startsWith(BccRatesParser.BCC_ENTITY_PREFIX) }
                .map { entity ->
                    BankRate(
                        entity = entity.entity,
                        currency = entity.currency,
                        buy = entity.buy,
                        buyDelta = entity.buyDelta,
                        sell = entity.sell,
                        sellDelta = entity.sellDelta,
                        timestamp = Instant.ofEpochMilli(entity.timestampEpochMillis)
                            .atZone(HavanaTime.ZONE_ID),
                        isApproximateTimestamp = entity.isApproximateTimestamp
                    )
                }
        }

        val preservedCommercial = if (informalSnapshot.formal.isEmpty()) {
            existingFormal
                .filterNot { it.entity.startsWith(BccRatesParser.BCC_ENTITY_PREFIX) }
                .map { entity ->
                    BankRate(
                        entity = entity.entity,
                        currency = entity.currency,
                        buy = entity.buy,
                        buyDelta = entity.buyDelta,
                        sell = entity.sell,
                        sellDelta = entity.sellDelta,
                        timestamp = Instant.ofEpochMilli(entity.timestampEpochMillis)
                            .atZone(HavanaTime.ZONE_ID),
                        isApproximateTimestamp = entity.isApproximateTimestamp
                    )
                }
        } else {
            informalSnapshot.formal.filterNot { it.entity.startsWith(BccRatesParser.BCC_ENTITY_PREFIX) }
        }

        val combinedFormal = bccRates + preservedCommercial
        val existingBccTs = existingFormalSnap?.snapshot?.formalTimestampEpochMillis?.let {
            Instant.ofEpochMilli(it).atZone(HavanaTime.ZONE_ID)
        }
        val formalTs = bccSnapshot?.formalTimestamp
            ?: informalSnapshot.formalTimestamp
            ?: existingBccTs

        return informalSnapshot.copy(
            formal = combinedFormal,
            formalTimestamp = formalTs,
            isFormalApproximate = bccSnapshot?.isFormalApproximate ?: informalSnapshot.isFormalApproximate,
            historicalOfficial = informalSnapshot.historicalOfficial + bccSnapshot?.historicalOfficial.orEmpty()
        )
    }

    private suspend fun persistFormalOnly(
        workerFormal: WorkerFormalPayload?,
        bccState: BccFetchState
    ) {
        val bccSnapshot = (bccState as? BccFetchState.Success)?.outcome?.snapshot
        val existingFormal = dao.getLatestFormalSnapshotOnce()?.formalRates.orEmpty()
        val commercial = if (!workerFormal?.rates.isNullOrEmpty()) {
            workerFormal.rates
        } else {
            existingFormal
                .filterNot { it.entity.startsWith(BccRatesParser.BCC_ENTITY_PREFIX) }
                .map { entity ->
                    BankRate(
                        entity = entity.entity,
                        currency = entity.currency,
                        buy = entity.buy,
                        buyDelta = entity.buyDelta,
                        sell = entity.sell,
                        sellDelta = entity.sellDelta,
                        timestamp = Instant.ofEpochMilli(entity.timestampEpochMillis)
                            .atZone(HavanaTime.ZONE_ID),
                        isApproximateTimestamp = entity.isApproximateTimestamp
                    )
                }
        }
        val bccRates = bccSnapshot?.formal ?: existingFormal
            .filter { it.entity.startsWith(BccRatesParser.BCC_ENTITY_PREFIX) }
            .map { entity ->
                BankRate(
                    entity = entity.entity,
                    currency = entity.currency,
                    buy = entity.buy,
                    buyDelta = entity.buyDelta,
                    sell = entity.sell,
                    sellDelta = entity.sellDelta,
                    timestamp = Instant.ofEpochMilli(entity.timestampEpochMillis)
                        .atZone(HavanaTime.ZONE_ID),
                    isApproximateTimestamp = entity.isApproximateTimestamp
                )
            }
        val combined = bccRates + commercial
        if (combined.isEmpty()) return
        val formalTs = bccSnapshot?.formalTimestamp
            ?: workerFormal?.timestamp
            ?: ZonedDateTime.now(HavanaTime.ZONE_ID)
        val snapshotToSave = WebSnapshot(
            informal = emptyList(),
            formal = combined,
            source = if (bccSnapshot != null) DataSourceType.BCC else DataSourceType.API,
            informalTimestamp = formalTs,
            formalTimestamp = formalTs,
            isFormalApproximate = bccSnapshot?.isFormalApproximate ?: (workerFormal?.isApproximate ?: true),
            fetchedAt = ZonedDateTime.now(HavanaTime.ZONE_ID)
        )
        saveSnapshotIfChanged(snapshotToSave)
        if (bccSnapshot != null) {
            saveOfficialHistoryPoints(bccSnapshot.historicalOfficial, bccSnapshot.formalTimestamp ?: bccSnapshot.fetchedAt)
        }
    }

    private suspend fun saveSnapshotWithBackfill(snapshot: WebSnapshot): Boolean =
        persistenceMutex.withLock {
            val changed = saveSnapshotIfChangedInternal(snapshot)
            saveInformalHistoryBackfillInternal(
                points = snapshot.historicalInformal,
                currentInformalTimestamp = snapshot.informalTimestamp
            )
            saveOfficialHistoryPointsInternal(
                points = snapshot.historicalOfficial,
                referenceTime = snapshot.formalTimestamp ?: snapshot.fetchedAt
            )
            changed
        }

    private suspend fun saveInformalHistoryBackfill(
        points: List<RateEntry>,
        currentInformalTimestamp: ZonedDateTime
    ) = persistenceMutex.withLock {
        saveInformalHistoryBackfillInternal(points, currentInformalTimestamp)
    }

    private suspend fun saveInformalHistoryBackfillInternal(
        points: List<RateEntry>,
        currentInformalTimestamp: ZonedDateTime
    ) {
        if (points.isEmpty()) return
        val currentMillis = currentInformalTimestamp.toInstant().toEpochMilli()
        val cutoffMillis = (currentMillis - INFORMAL_HISTORY_RETENTION_DAYS * MILLIS_PER_DAY).coerceAtLeast(0L)
        val existingEntries = dao.getRecentEntriesOnce(cutoffMillis)
        val existingKeys = existingEntries.mapTo(mutableSetOf()) { entry ->
            val date = Instant.ofEpochMilli(entry.timestampEpochMillis)
                .atZone(HavanaTime.ZONE_ID)
                .toLocalDate()
            entry.code.uppercase() to date
        }

        val currentLocalDate = currentInformalTimestamp.withZoneSameInstant(HavanaTime.ZONE_ID).toLocalDate()
        val candidates = points
            .filter { entry ->
                val millis = entry.timestamp.toInstant().toEpochMilli()
                val entryDate = entry.timestamp.withZoneSameInstant(HavanaTime.ZONE_ID).toLocalDate()
                entry.cup.isFinite() &&
                    entry.cup > 0.0 &&
                    millis in cutoffMillis until currentMillis &&
                    entryDate != currentLocalDate
            }
            .distinctBy {
                it.code.uppercase() to it.timestamp.withZoneSameInstant(HavanaTime.ZONE_ID).toLocalDate()
            }
            .filter {
                val key = it.code.uppercase() to it.timestamp.withZoneSameInstant(HavanaTime.ZONE_ID).toLocalDate()
                key !in existingKeys
            }

        if (candidates.isEmpty()) return

        val groupedByDay = candidates
            .groupBy { it.timestamp.withZoneSameInstant(HavanaTime.ZONE_ID).toLocalDate() }
            .toSortedMap()

        for ((_, dayEntries) in groupedByDay) {
            val dayTimestamp = dayEntries.maxOf { it.timestamp.toInstant().toEpochMilli() }
            val sourceId = dayEntries.first().source
            val snapshotEntity = RateSnapshotEntity(
                source = sourceId,
                fetchedAtEpochMillis = dayTimestamp,
                informalTimestampEpochMillis = dayTimestamp,
                formalTimestampEpochMillis = null,
                isInformalApproximate = true,
                isFormalApproximate = false
            )
            val rateEntities = dayEntries.map { entry ->
                RateEntryEntity(
                    snapshotId = 0L,
                    code = entry.code.uppercase(),
                    name = entry.name,
                    cup = entry.cup,
                    delta24h = entry.delta24h?.takeIf { it.isFinite() },
                    timestampEpochMillis = entry.timestamp.toInstant().toEpochMilli(),
                    source = entry.source,
                    isApproximateTimestamp = entry.isApproximateTimestamp
                )
            }
            dao.insertFullSnapshot(snapshotEntity, rateEntities, emptyList())
        }
    }

    private suspend fun saveOfficialHistoryPoints(
        points: List<OfficialHistoryPoint>,
        referenceTime: ZonedDateTime
    ) = persistenceMutex.withLock {
        saveOfficialHistoryPointsInternal(points, referenceTime)
    }

    private suspend fun saveOfficialHistoryPointsInternal(
        points: List<OfficialHistoryPoint>,
        referenceTime: ZonedDateTime
    ) {
        if (points.isEmpty()) return
        val refMillis = referenceTime.toInstant().toEpochMilli()
        val cutoffMillis = (refMillis - HISTORICAL_RANGE_DAYS * MILLIS_PER_DAY).coerceAtLeast(0L)
        val existing = dao.getOfficialHistorySinceOnce(cutoffMillis)
        val existingKeys = existing.mapTo(mutableSetOf()) { pt ->
            val day = Instant.ofEpochMilli(pt.timestampEpochMillis)
                .atZone(HavanaTime.ZONE_ID)
                .toLocalDate()
            Triple(pt.currency.uppercase(), pt.segment, day)
        }

        val toInsert = points
            .filter { it.cup.isFinite() && it.cup > 0.0 && it.timestampEpochMillis >= cutoffMillis }
            .distinctBy { pt ->
                val day = Instant.ofEpochMilli(pt.timestampEpochMillis)
                    .atZone(HavanaTime.ZONE_ID)
                    .toLocalDate()
                Triple(pt.currency.uppercase(), pt.segment, day)
            }
            .mapNotNull { pt ->
                val day = Instant.ofEpochMilli(pt.timestampEpochMillis)
                    .atZone(HavanaTime.ZONE_ID)
                    .toLocalDate()
                val key = Triple(pt.currency.uppercase(), pt.segment, day)
                if (key in existingKeys) return@mapNotNull null
                existingKeys.add(key)
                OfficialHistoryEntity(
                    currency = pt.currency.uppercase(),
                    segment = pt.segment,
                    cup = pt.cup,
                    timestampEpochMillis = pt.timestampEpochMillis,
                    source = pt.source
                )
            }

        if (toInsert.isNotEmpty()) {
            dao.insertOfficialHistoryPoints(toInsert)
        }
    }

    private suspend fun evaluateAndNotifyAlertsSafely(
        informalRates: List<RateEntry>,
        publicationTimestampMillis: Long?,
        isStale: Boolean
    ) {
        if (informalRates.isEmpty()) return
        if (!RatesFreshnessPolicy.isFreshForAlerts(publicationTimestampMillis, clockMillis(), isStale)) {
            return
        }
        try {
            val prefs = preferencesStore.getPreferencesOnce()
            val evaluation = RateAlertEvaluator.evaluate(informalRates, prefs)
            if (evaluation.baselinesToSeed.isNotEmpty()) {
                preferencesStore.updateRiseBaselinesIfMissing(evaluation.baselinesToSeed)
            }
            val alertTokensToFire = evaluation.alertsToFire.mapTo(mutableSetOf()) { it.triggerToken() }
            val finalTriggered = evaluation.updatedTriggeredCodes.toMutableSet()
            if (evaluation.alertsToFire.isNotEmpty()) {
                val delivery = rateAlertNotifier.notifyAlertsWithResult(evaluation.alertsToFire)
                // Conservar como pendientes los tokens que fallaron o fueron bloqueados por permisos
                val notDelivered = alertTokensToFire - delivery.deliveredTokens
                finalTriggered.removeAll(notDelivered)
            }
            if (finalTriggered != prefs.triggeredAlertCurrencies) {
                preferencesStore.setTriggeredAlertCurrencies(finalTriggered)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Un fallo al emitir alertas locales no debe invalidar la sincronización guardada.
        }
    }

    private suspend fun updateWidgetsSafely() {
        try {
            widgetUpdater.updateAllWidgets()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Un error en la actualización del widget no invalida una sincronización ya persistida.
        }
    }

    private suspend inline fun <T> runSuspendCatching(crossinline block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }

    internal suspend fun saveSnapshotIfChanged(snapshot: WebSnapshot): Boolean =
        persistenceMutex.withLock {
            saveSnapshotIfChangedInternal(snapshot)
        }

    private suspend fun saveSnapshotIfChangedInternal(snapshot: WebSnapshot): Boolean {
        val validInformal = snapshot.informal.filter { it.cup.isFinite() && it.cup > 0.0 }
        val validFormal = snapshot.formal.filter {
            it.buy.isFinite() && it.buy > 0.0 && it.sell.isFinite() && it.sell > 0.0
        }

        val latestInformal = dao.getLatestInformalSnapshotOnce()
        val latestFormal = dao.getLatestFormalSnapshotOnce()

        val informalMillis = snapshot.informalTimestamp.toInstant().toEpochMilli()
        val formalMillis = snapshot.formalTimestamp?.toInstant()?.toEpochMilli()
        val latestInformalMillis = latestInformal?.snapshot?.informalTimestampEpochMillis
        val latestFormalMillis = latestFormal?.snapshot?.formalTimestampEpochMillis

        val informalOlderThanStored = latestInformalMillis != null && informalMillis < latestInformalMillis
        val formalOlderThanStored = formalMillis != null &&
            latestFormalMillis != null &&
            formalMillis < latestFormalMillis

        val informalChanged = !informalOlderThanStored && hasInformalChanged(
            latest = latestInformal,
            incoming = validInformal
        )

        val formalChanged = !formalOlderThanStored && hasFormalChanged(
            latest = latestFormal,
            incoming = validFormal
        )

        if (!informalChanged && !formalChanged) {
            return false
        }

        val snapshotEntity = RateSnapshotEntity(
            source = snapshot.source.id,
            fetchedAtEpochMillis = snapshot.fetchedAt.toInstant().toEpochMilli(),
            informalTimestampEpochMillis = informalMillis,
            formalTimestampEpochMillis = if (formalChanged) formalMillis else null,
            isInformalApproximate = snapshot.isInformalApproximate,
            isFormalApproximate = if (formalChanged) snapshot.isFormalApproximate else false
        )

        val rateEntities = if (informalChanged) {
            validInformal.map { entry ->
                RateEntryEntity(
                    snapshotId = 0L,
                    code = entry.code,
                    name = entry.name,
                    cup = entry.cup,
                    delta24h = entry.delta24h?.takeIf { it.isFinite() },
                    timestampEpochMillis = entry.timestamp.toInstant().toEpochMilli(),
                    source = entry.source,
                    isApproximateTimestamp = entry.isApproximateTimestamp
                )
            }
        } else {
            emptyList()
        }

        val bankEntities = if (formalChanged) {
            validFormal.map { bank ->
                BankRateEntity(
                    snapshotId = 0L,
                    entity = bank.entity,
                    currency = bank.currency,
                    buy = bank.buy,
                    buyDelta = bank.buyDelta?.takeIf { it.isFinite() },
                    sell = bank.sell,
                    sellDelta = bank.sellDelta?.takeIf { it.isFinite() },
                    timestampEpochMillis = bank.timestamp.toInstant().toEpochMilli(),
                    isApproximateTimestamp = bank.isApproximateTimestamp
                )
            }
        } else {
            emptyList()
        }

        dao.insertFullSnapshot(snapshotEntity, rateEntities, bankEntities)
        return true
    }

    private fun hasInformalChanged(
        latest: SnapshotWithRates?,
        incoming: List<RateEntry>
    ): Boolean {
        if (incoming.isEmpty()) return false
        if (latest == null) return true

        val latestSig = latest.informalRates
            .sortedBy { it.code.uppercase() }
            .map { InformalKey(it.code.uppercase(), norm(it.cup), normNullable(it.delta24h)) }
        val incomingSig = incoming
            .sortedBy { it.code.uppercase() }
            .map { InformalKey(it.code.uppercase(), norm(it.cup), normNullable(it.delta24h)) }

        return latestSig != incomingSig
    }

    private fun hasFormalChanged(
        latest: SnapshotWithRates?,
        incoming: List<BankRate>
    ): Boolean {
        if (incoming.isEmpty()) return false
        if (latest == null) return true

        val latestSig = latest.formalRates
            .sortedWith(compareBy({ it.entity.uppercase() }, { it.currency.uppercase() }))
            .map {
                FormalKey(
                    entity = it.entity.uppercase(),
                    currency = it.currency.uppercase(),
                    buyScaled = norm(it.buy),
                    buyDeltaScaled = normNullable(it.buyDelta),
                    sellScaled = norm(it.sell),
                    sellDeltaScaled = normNullable(it.sellDelta)
                )
            }
        val incomingSig = incoming
            .sortedWith(compareBy({ it.entity.uppercase() }, { it.currency.uppercase() }))
            .map {
                FormalKey(
                    entity = it.entity.uppercase(),
                    currency = it.currency.uppercase(),
                    buyScaled = norm(it.buy),
                    buyDeltaScaled = normNullable(it.buyDelta),
                    sellScaled = norm(it.sell),
                    sellDeltaScaled = normNullable(it.sellDelta)
                )
            }

        return latestSig != incomingSig
    }

    private fun norm(value: Double): Long = round(value * 10_000.0).toLong()
    private fun normNullable(value: Double?): Long? = value?.takeIf { it.isFinite() }?.let(::norm)

    private data class InformalKey(
        val code: String,
        val cupScaled: Long,
        val deltaScaled: Long?
    )

    private data class FormalKey(
        val entity: String,
        val currency: String,
        val buyScaled: Long,
        val buyDeltaScaled: Long?,
        val sellScaled: Long,
        val sellDeltaScaled: Long?
    )

    private fun formalEntityOrder(entity: String): Int = when {
        entity == "${BccRatesParser.BCC_ENTITY_PREFIX} (${BccRatesParser.SEGMENT_DEFAULT})" -> 0
        entity == "${BccRatesParser.BCC_ENTITY_PREFIX} (${BccRatesParser.SEGMENT_POPULATION})" -> 1
        entity == "${BccRatesParser.BCC_ENTITY_PREFIX} (${BccRatesParser.SEGMENT_SPECIAL})" -> 2
        entity.startsWith(BccRatesParser.BCC_ENTITY_PREFIX) -> 3
        else -> 10
    }

    private fun currencyPriorityOrder(code: String): Int {
        val idx = FORMAL_CURRENCY_ORDER.indexOf(code.uppercase())
        return if (idx >= 0) idx else 100
    }

    companion object {
        const val HISTORICAL_RANGE_DAYS = 30
        const val INFORMAL_HISTORY_RETENTION_DAYS = 365L
        private const val HISTORY_SYNC_COOLDOWN_MILLIS = 6L * 60L * 60L * 1000L
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
        private val FORMAL_CURRENCY_ORDER = listOf(
            "USD", "EUR", "CAD", "GBP", "MLC", "MXN", "CHF", "AUD", "RUB", "CNY", "JPY", "DKK", "NOK", "SEK"
        )
    }
}
