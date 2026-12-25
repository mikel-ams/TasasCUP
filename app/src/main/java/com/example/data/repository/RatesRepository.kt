package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.db.BankRateEntity
import com.example.data.local.db.OfficialHistoryEntity
import com.example.data.local.db.RateEntryEntity
import com.example.data.local.db.RateSnapshotEntity
import com.example.data.local.db.SnapshotWithRates
import com.example.data.local.db.TasasDao
import com.example.data.local.db.TasasDatabase
import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.remote.parser.BccRatesParser
import com.example.data.remote.source.BccRatesDataSource
import com.example.data.remote.source.CubaDivisasDataSource
import com.example.data.remote.source.WorkerNetworkDiagnostics
import com.example.data.remote.source.TasasCupApiDataSource
import com.example.data.remote.source.WorkerFormalPayload
import com.example.domain.model.AlertCurrencies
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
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
    val lastSyncAttemptAt: ZonedDateTime? = null,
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
    private val rateAlertNotifier: RateAlertNotifier = NoOpRateAlertNotifier,
    private val transactionRunner: suspend (suspend () -> Unit) -> Unit = { block -> block() }
) {
    @Inject
    constructor(
        database: TasasDatabase,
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
        rateAlertNotifier = rateAlertNotifier,
        transactionRunner = { block -> database.withTransaction { block() } }
    )

    private val syncMutex = Mutex()
    private val historyMutex = Mutex()
    private val persistenceMutex = Mutex()

    fun observeLatestRates(includeHistoricalRange: Boolean = true): Flow<RatesBundle?> {
        val recentEntriesFlow = if (!includeHistoricalRange) flowOf(emptyList<RateEntryEntity>()) else dao.observeLatestInformalSnapshot().map { it?.snapshot?.informalTimestampEpochMillis }.distinctUntilChanged().flatMapLatest { timestamp ->
            val windowEnd = timestamp ?: clockMillis()
            val windowStart = (windowEnd - HISTORICAL_RANGE_DAYS * MILLIS_PER_DAY).coerceAtLeast(0L)
            if (timestamp == null) {
                flowOf(emptyList())
            } else {
                dao.observeRecentEntries(windowStart).map { entries ->
                    entries.filter { it.timestampEpochMillis in windowStart..windowEnd }
                }
            }
        }

        val rangesFlow = recentEntriesFlow.distinctUntilChanged().map { entries ->
            preferredHistoryRows(entries).groupBy { AlertCurrencies.normalizeCode(it.code) }.mapValues { (_, list) ->
                if (list.size < 2) {
                    null
                } else {
                    val min = list.minOf { it.cup }
                    val max = list.maxOf { it.cup }
                    if (max > min) min to max else null
                }
            }
        }
        return combine(
            dao.observeLatestInformalSnapshot(),
            dao.observeLatestFormalSnapshot(),
            rangesFlow,
            preferencesStore.preferencesFlow
        ) { informalSnap, formalSnap, rangesByCode, prefs ->
            if (informalSnap == null && formalSnap == null) return@combine null

            val informalList = informalSnap?.informalRates.orEmpty().map { entity ->
                val normalizedCode = AlertCurrencies.normalizeCode(entity.code)
                val historicalRange = rangesByCode[normalizedCode]
                val currentSnapshot = checkNotNull(informalSnap).snapshot
                val instant = Instant.ofEpochMilli(currentSnapshot.informalTimestampEpochMillis)
                RateEntry(
                    code = normalizedCode,
                    name = entity.name,
                    cup = entity.cup,
                    delta24h = entity.delta24h,
                    timestamp = instant.atZone(HavanaTime.displayZoneFor(instant)),
                    source = currentSnapshot.source,
                    historicalMinCup = historicalRange?.first,
                    historicalMaxCup = historicalRange?.second,
                    historicalRangeDays = HISTORICAL_RANGE_DAYS,
                    isApproximateTimestamp = currentSnapshot.isInformalApproximate
                )
            }

            val formalList = formalSnap?.formalRates.orEmpty()
                .filter { prefs.includeBccOfficial || !it.entity.startsWith(BccRatesParser.BCC_ENTITY_PREFIX) }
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
            val formalTs = formalList.maxByOrNull { it.timestamp.toInstant() }?.timestamp
            // CEO-019: separar hora de actualización exitosa de último intento (que puede fallar).
            val latestFetchedMillis = listOfNotNull(
                informalSnap?.snapshot?.fetchedAtEpochMillis,
                formalSnap?.snapshot?.fetchedAtEpochMillis,
                prefs.workerLastSuccessfulFetchMillis
            ).maxOrNull()
            val lastFetchedAt = latestFetchedMillis?.let {
                val instant = Instant.ofEpochMilli(it)
                instant.atZone(HavanaTime.displayZoneFor(instant))
            }
            val lastSyncAttemptAt = prefs.lastSyncAttemptEpochMillis?.let {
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
                isFormalApproximate = formalList.any { it.isApproximateTimestamp },
                lastFetchedAt = lastFetchedAt,
                lastSyncAttemptAt = lastSyncAttemptAt,
                apiStatus = prefs.workerStatus,
                isStale = prefs.workerStale ||
                    prefs.workerStatus == ApiDataStatus.STALE ||
                    freshness.isStale,
                isDegraded = prefs.workerStatus == ApiDataStatus.DEGRADED,
                workerLastError = prefs.workerLastError,
                availableHistoryDays = prefs.workerAvailableHistoryDays,
                requestedHistoryDays = prefs.workerRequestedHistoryDays
            )
        }.flowOn(Dispatchers.Default).buffer(0)
    }

    private fun historyQueryStart(since: Long): Long =
        if (since == Long.MIN_VALUE) since else HavanaTime.localDateTimeToInstant(
            HavanaTime.localDateFor(Instant.ofEpochMilli(since)).atStartOfDay()
        ).toEpochMilli()

    // Expand only when needed. The all-history fallback preserves sparse/offline charts.
    suspend fun recentWidgetHistory(code: String): List<RateHistoryPoint> {
        val cutoff = clockMillis() - 30L * MILLIS_PER_DAY
        val recent = observeHistoryForCurrency(code, cutoff).first()
        return if (recent.size >= 14) recent.takeLast(14)
        else observeHistoryForCurrency(code).first().takeLast(14)
    }

    fun observeHistoryForCurrency(code: String, since: Long = Long.MIN_VALUE): Flow<List<RateHistoryPoint>> =
        dao.observeHistoryForCurrency(AlertCurrencies.normalizeCode(code), historyQueryStart(since)).map { list ->
            preferredHistoryRows(list).asSequence().filter { it.timestampEpochMillis >= since }.map { entity ->
                RateHistoryPoint(
                    code = AlertCurrencies.normalizeCode(entity.code),
                    cup = entity.cup,
                    delta24h = entity.delta24h,
                    timestampEpochMillis = entity.timestampEpochMillis,
                    source = entity.source
                )
            }.toList()
        }.flowOn(Dispatchers.Default).buffer(0)

    fun observeMultiCurrencyHistory(codes: List<String>, since: Long = Long.MIN_VALUE): Flow<Map<String, List<RateHistoryPoint>>> {
        if (codes.isEmpty()) return flowOf(emptyMap())
        val normalized = codes.map(AlertCurrencies::normalizeCode).distinct()
        return dao.observeHistoryForCurrencies(normalized, historyQueryStart(since)).map { entries ->
            val grouped = preferredHistoryRows(entries).filter { it.timestampEpochMillis >= since }.groupBy { AlertCurrencies.normalizeCode(it.code) }
            normalized.associateWith { code ->
                grouped[code].orEmpty().map { entity ->
                    RateHistoryPoint(
                        code = AlertCurrencies.normalizeCode(entity.code),
                        cup = entity.cup,
                        delta24h = entity.delta24h,
                        timestampEpochMillis = entity.timestampEpochMillis,
                        source = entity.source
                    )
                }
            }
        }.flowOn(Dispatchers.Default).buffer(0)
    }

    fun observeKnownCurrencyCodes(): Flow<List<String>> = dao.observeKnownCurrencyCodes().map { codes ->
        codes.map(AlertCurrencies::normalizeCode).distinct()
    }

    fun observeOfficialHistoryForCurrency(
        currency: String,
        segment: String,
        since: Long = Long.MIN_VALUE
    ): Flow<List<RateHistoryPoint>> =
        dao.observeOfficialHistoryForCurrency(currency.uppercase(), segment, since).map { list ->
            list.map { entity ->
                RateHistoryPoint(
                    code = entity.currency,
                    cup = entity.cup,
                    delta24h = null,
                    timestampEpochMillis = entity.timestampEpochMillis,
                    source = entity.source
                )
            }
        }.flowOn(Dispatchers.Default).buffer(0)

    fun observeOfficialMultiCurrencyHistory(
        currencies: List<String>,
        segment: String,
        since: Long = Long.MIN_VALUE
    ): Flow<Map<String, List<RateHistoryPoint>>> {
        if (currencies.isEmpty()) return flowOf(emptyMap())
        val normalized = currencies.map { it.uppercase() }.distinct()
        return dao.observeOfficialHistoryForCurrencies(normalized, segment, since).map { entries ->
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
        }.flowOn(Dispatchers.Default).buffer(0)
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
            val lastSuccess = prefs.lastSyncAttemptEpochMillis
            val refreshMs = prefs.workerRefreshIntervalSeconds.coerceAtLeast(60).toLong() * 1_000L
            if (lastSuccess != null && now - lastSuccess in 0L until refreshMs && !prefs.workerStale && prefs.workerStatus == ApiDataStatus.OK) {
                return@withLock SyncResult.UpToDate
            }
        }

        // 1. Lanzar en paralelo principal informal y fuentes secundarias (formal API / BCC)
        val historyCooldownExpired = prefs.workerLastHistorySyncMillis == null ||
            (now - prefs.workerLastHistorySyncMillis) >= HISTORY_SYNC_COOLDOWN_MILLIS
        val shouldFetchHistory = historyCooldownExpired ||
            (prefs.workerLastHistorySyncMillis?.let { now - it >= HISTORY_PARTIAL_RETRY_MILLIS } == true &&
                !hasSufficientInformalHistory(now))

        return@withLock coroutineScope {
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
            val primaryResult = runSuspendCatching {
                apiDataSource.fetchRatesAndHistory(
                    includeHistory = false,
                    historyDays = TasasCupApiDataSource.DEFAULT_HISTORY_DAYS,
                    forceRefresh = forceRefresh
                )
            }

            if (primaryResult.isSuccess) {
                val result = primaryResult.getOrThrow()
                val nowForSanitize = clockMillis()
                val (sanitizedInstant, wasFuture) = RatesFreshnessPolicy.sanitizePublicationInstant(
                    candidateMillis = result.snapshot.informalTimestamp.toInstant().toEpochMilli(),
                    nowMillis = nowForSanitize
                )
                val sanitizedTs = sanitizedInstant.atZone(HavanaTime.displayZoneFor(sanitizedInstant))
                val sanitizedIncomingInformal = sanitizeRateEntries(
                    entries = result.snapshot.informal,
                    fallbackTs = sanitizedTs,
                    forceApproximate = wasFuture,
                    nowMillis = nowForSanitize
                )
                val enrichedInformal = enrichMissingDeltasFromRoom(
                    incoming = sanitizedIncomingInformal,
                    referenceTimestamp = sanitizedTs
                )
                val informalOnlySnapshot = result.snapshot.copy(
                    informal = enrichedInformal,
                    informalTimestamp = sanitizedTs,
                    isInformalApproximate = result.snapshot.isInformalApproximate || wasFuture,
                    formal = emptyList(),
                    formalTimestamp = null,
                    isFormalApproximate = false,
                    historicalInformal = emptyList(),
                    historicalOfficial = emptyList()
                )

                // CEO-011: persistir primero la tasa informal sin esperar por fuentes secundarias lentas
                val recoverFromApproximate = result.meta.status == ApiDataStatus.OK && !result.meta.stale &&
                    !wasFuture && !informalOnlySnapshot.isInformalApproximate &&
                    !RatesFreshnessPolicy.isFutureTimestamp(sanitizedTs.toInstant().toEpochMilli(), nowForSanitize) &&
                    nowForSanitize - sanitizedTs.toInstant().toEpochMilli() in 0L..25 * 60_000L
                val persistInformalResult = runSuspendCatching {
                    saveSnapshotWithBackfill(informalOnlySnapshot, recoverFromApproximate)
                }
                if (persistInformalResult.isFailure) {
                    formalDeferred.cancel()
                    bccDeferred.cancel()
                    return@coroutineScope SyncResult.Failure(
                        message = "Error al guardar los datos locales",
                        hasCachedData = hasCached
                    )
                }
                val informalOutcome = persistInformalResult.getOrThrow()
                val saveNow = clockMillis()
                val effectiveFreshness = RatesFreshnessPolicy.evaluate(
                    source = DataSourceType.API,
                    publicationTimestampMillis = sanitizedTs.toInstant().toEpochMilli(),
                    nowMillis = saveNow,
                    apiStatus = result.meta.status,
                    apiReportedStale = result.meta.stale,
                    isApproximate = informalOnlySnapshot.isInformalApproximate
                )
                // CEO-010: solo actualizar reloj exitoso y evaluar alertas si la lectura informal fue aceptada
                if (informalOutcome.acceptedInformal) {
                    preferencesStore.updateWorkerMetadata(
                        status = result.meta.status,
                        stale = result.meta.stale || effectiveFreshness.isStale || wasFuture,
                        lastError = result.meta.lastError,
                        lastSuccessfulFetchMillis = result.meta.lastSuccessfulFetchMillis ?: saveNow,
                        refreshIntervalSeconds = result.meta.refreshIntervalSeconds,
                        attemptMillis = saveNow
                    )
                    evaluateAndNotifyAlertsSafely(
                        informalRates = enrichedInformal,
                        publicationTimestampMillis = sanitizedTs.toInstant().toEpochMilli(),
                        isStale = result.meta.stale || effectiveFreshness.isStale || wasFuture || informalOnlySnapshot.isInformalApproximate || enrichedInformal.any { it.isApproximateTimestamp }
                    )
                } else {
                    // API is reachable even when the locally stored publication is newer.
                    preferencesStore.updateWorkerMetadata(
                        status = result.meta.status, stale = result.meta.stale,
                        lastError = "primary_available_newer_local_data",
                        lastSuccessfulFetchMillis = result.meta.lastSuccessfulFetchMillis ?: saveNow,
                        refreshIntervalSeconds = result.meta.refreshIntervalSeconds, attemptMillis = saveNow
                    )
                }
                WorkerNetworkDiagnostics.record(
                    if (informalOutcome.acceptedInformal) "PRIMARY_ACCEPTED" else "PRIMARY_VALID_LOCAL_NEWER"
                )
                updateWidgetsSafely()

                // Histórico independiente: nunca bloquea la primera persistencia ni invalida la tasa actual.
                val historyDeferred = async {
                    if (shouldFetchHistory && informalOutcome.acceptedInformal) {
                        runSuspendCatching {
                            // El mutex comparte coordinación con ampliaciones de rango de la pantalla Historial.
                            syncHistoryForRange(TasasCupApiDataSource.DEFAULT_HISTORY_DAYS).getOrThrow()
                        }
                    }
                    if (result.snapshot.historicalInformal.isNotEmpty()) {
                        runSuspendCatching {
                            saveInformalHistoryBackfill(result.snapshot.historicalInformal, sanitizedTs)
                        }
                    }
                    Unit
                }

                // 2. Completar fuentes secundarias (formal API / BCC) de forma aislada sin bloquear lo informal
                val workerFormal = formalDeferred.await()
                val bccState = bccDeferred.await()
                val formalChanged = if (workerFormal != null || bccState is BccFetchState.Success) {
                    val savedFormal = runSuspendCatching {
                        persistFormalOnly(workerFormal, bccState, includeBcc = prefs.includeBccOfficial)
                    }
                    if (savedFormal.isSuccess && bccState is BccFetchState.Success) {
                        preferencesStore.updateBccCacheHeaders(
                            etag = bccState.outcome.etag,
                            lastModified = bccState.outcome.lastModified,
                            attemptMillis = clockMillis()
                        )
                    }
                    savedFormal.getOrNull() == true
                } else {
                    false
                }

                historyDeferred.await()
                if (informalOutcome.acceptedInformal && enrichedInformal.any { it.delta24h == null }) {
                    runSuspendCatching {
                        persistenceMutex.withLock {
                            transactionRunner {
                                val current = dao.getLatestInformalSnapshotOnce()
                                if (current != null && current.snapshot.informalTimestampEpochMillis == sanitizedTs.toInstant().toEpochMilli()) {
                                    val deltas = enrichMissingDeltasFromRoom(enrichedInformal, sanitizedTs)
                                        .associateBy { AlertCurrencies.normalizeCode(it.code) }
                                    current.informalRates.forEach { row ->
                                        val delta = deltas[AlertCurrencies.normalizeCode(row.code)]?.delta24h
                                        if (row.delta24h == null && delta != null && delta.isFinite()) {
                                            dao.fillMissingDelta(row.id, delta)
                                        }
                                    }
                                }
                            }
                        }
                        updateWidgetsSafely()
                    }
                }
                val anyChanged = informalOutcome.changed || formalChanged
                return@coroutineScope if (anyChanged && informalOutcome.acceptedInformal) {
                    SyncResult.Updated(
                        source = DataSourceType.API,
                        usedFallback = false,
                        apiStatus = result.meta.status,
                        isStale = result.meta.stale || effectiveFreshness.isStale || wasFuture
                    )
                } else {
                    SyncResult.UpToDate
                }
            }

            // 3. Keep source provenance; report only a safe exception type.
            WorkerNetworkDiagnostics.record("PRIMARY_FAILED:${primaryResult.exceptionOrNull()?.javaClass?.simpleName ?: "unknown"}")
            WorkerNetworkDiagnostics.record("FALLBACK_BEGIN")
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
                        val sanitizedEntries = sanitizeRateEntries(
                            entries = outcome.snapshot.informal,
                            fallbackTs = sanitizedTs,
                            forceApproximate = wasFuture,
                            nowMillis = saveNowBeforePersist
                        )
                        val sanitizedSnapshot = outcome.snapshot.copy(
                            informal = sanitizedEntries,
                            informalTimestamp = sanitizedTs,
                            isInformalApproximate = outcome.snapshot.isInformalApproximate || wasFuture
                        )
                        val persistResult = runSuspendCatching { saveSnapshotWithBackfill(sanitizedSnapshot) }
                        if (persistResult.isFailure) {
                            formalDeferred.cancel()
                            bccDeferred.cancel()
                            return@coroutineScope SyncResult.Failure(
                                message = "Error al guardar los datos locales",
                                hasCachedData = hasCached
                            )
                        }
                        val fallbackSave = persistResult.getOrThrow()
                        WorkerNetworkDiagnostics.record(
                            if (fallbackSave.acceptedInformal) "FALLBACK_ACCEPTED" else "FALLBACK_REJECTED"
                        )
                        val saveNow = clockMillis()
                        val fallbackFreshness = RatesFreshnessPolicy.evaluate(
                            source = DataSourceType.CUBADIVISAS,
                            publicationTimestampMillis = sanitizedTs.toInstant().toEpochMilli(),
                            nowMillis = saveNow,
                            apiStatus = ApiDataStatus.DEGRADED,
                            apiReportedStale = false,
                            isApproximate = sanitizedSnapshot.isInformalApproximate
                        )
                        if (fallbackSave.acceptedInformal) {
                            preferencesStore.updateCubaDivisasCacheHeaders(
                                etag = outcome.etag,
                                lastModified = outcome.lastModified,
                                attemptMillis = saveNow
                            )
                            preferencesStore.updateWorkerMetadata(
                                status = ApiDataStatus.DEGRADED,
                                stale = fallbackFreshness.isStale || wasFuture,
                                lastError = "primary_unavailable",
                                lastSuccessfulFetchMillis = null,
                                refreshIntervalSeconds = null,
                                attemptMillis = saveNow
                            )
                            evaluateAndNotifyAlertsSafely(
                                informalRates = sanitizedEntries,
                                publicationTimestampMillis = sanitizedTs.toInstant().toEpochMilli(),
                                isStale = fallbackFreshness.isStale || wasFuture || sanitizedSnapshot.isInformalApproximate || sanitizedEntries.any { it.isApproximateTimestamp }
                            )
                        } else {
                            val cachedFreshness = RatesFreshnessPolicy.evaluate(
                                source = latestInformalSnap?.snapshot?.source?.let(DataSourceType::fromId) ?: DataSourceType.CACHE,
                                publicationTimestampMillis = latestInformalSnap?.snapshot?.informalTimestampEpochMillis,
                                nowMillis = saveNow,
                                apiStatus = ApiDataStatus.DEGRADED,
                                apiReportedStale = prefs.workerStale,
                                isApproximate = latestInformalSnap?.snapshot?.isInformalApproximate ?: false
                            )
                            preferencesStore.updateWorkerMetadata(
                                status = ApiDataStatus.DEGRADED,
                                stale = cachedFreshness.isStale,
                                lastError = "primary_unavailable_fallback_rejected",
                                lastSuccessfulFetchMillis = null,
                                refreshIntervalSeconds = null,
                                attemptMillis = saveNow
                            )
                        }
                        updateWidgetsSafely()

                        val workerFormal = formalDeferred.await()
                        val bccState = bccDeferred.await()
                        if (workerFormal != null || bccState is BccFetchState.Success) {
                            val savedFormal = runSuspendCatching {
                                persistFormalOnly(workerFormal, bccState, includeBcc = prefs.includeBccOfficial)
                            }
                            if (savedFormal.isSuccess && bccState is BccFetchState.Success) {
                                preferencesStore.updateBccCacheHeaders(
                                    etag = bccState.outcome.etag,
                                    lastModified = bccState.outcome.lastModified,
                                    attemptMillis = clockMillis()
                                )
                            }
                        }

                        return@coroutineScope if (!fallbackSave.acceptedInformal) {
                            SyncResult.Failure(
                                if (hasCached) "No se pudo actualizar; se conservan las últimas tasas válidas"
                                else "No se pudo obtener una tasa válida",
                                hasCached
                            )
                        } else if (fallbackSave.changed) {
                            SyncResult.Updated(
                                source = DataSourceType.CUBADIVISAS,
                                usedFallback = true,
                                apiStatus = ApiDataStatus.DEGRADED,
                                isStale = fallbackFreshness.isStale || wasFuture
                            )
                        } else {
                            SyncResult.UpToDate
                        }
                    }
                    is FetchOutcome.NotModified -> Unit // Primary failed; finish formal sources and report failure.
                }
            }

            // 4. Si solo llegaron datos formales/BCC aunque lo informal falló, conservar y guardar lo formal
            val workerFormal = formalDeferred.await()
            val bccState = bccDeferred.await()
            if (workerFormal != null || bccState is BccFetchState.Success) {
                val savedFormal = runSuspendCatching {
                    persistFormalOnly(workerFormal, bccState, includeBcc = prefs.includeBccOfficial)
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

            SyncResult.Failure(
                message = "No se pudo actualizar con la fuente principal. Consultar fuente alternativa.",
                hasCachedData = hasCached
            )
        }
    }

    private fun sanitizeRateEntries(
        entries: List<RateEntry>,
        fallbackTs: ZonedDateTime,
        forceApproximate: Boolean,
        nowMillis: Long
    ): List<RateEntry> = entries.map { entry ->
        val normalizedCode = AlertCurrencies.normalizeCode(entry.code)
        val (entryInstant, entryFuture) = RatesFreshnessPolicy.sanitizePublicationInstant(
            candidateMillis = entry.timestamp.toInstant().toEpochMilli(),
            nowMillis = nowMillis
        )
        val effectiveTs = when {
            forceApproximate -> fallbackTs
            entryFuture -> entryInstant.atZone(HavanaTime.displayZoneFor(entryInstant))
            else -> entry.timestamp
        }
        entry.copy(
            code = normalizedCode,
            timestamp = effectiveTs,
            isApproximateTimestamp = entry.isApproximateTimestamp || forceApproximate || entryFuture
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
            historySyncMillis = if (payload.entries.isNotEmpty()) clockMillis() else preferencesStore.getPreferencesOnce().workerLastHistorySyncMillis ?: 0L,
            requestedDays = payload.requestedDays,
            availableDays = payload.availableDays
        )
        if (payload.entries.isEmpty()) {
            Result.failure(IOException("Historial vacío"))
        } else {
            Result.success(Unit)
        }
    }

    private suspend fun hasSufficientInformalHistory(nowMillis: Long): Boolean {
        val cutoff = (nowMillis - 7L * MILLIS_PER_DAY).coerceAtLeast(0L)
        val codes = dao.getLatestInformalSnapshotOnce()?.informalRates.orEmpty()
            .map { AlertCurrencies.normalizeCode(it.code) }.toSet()
        if (codes.isEmpty()) return false
        val daysByCode = dao.getRecentEntriesOnce(cutoff)
            .filter { it.timestampEpochMillis <= nowMillis }
            .groupBy { AlertCurrencies.normalizeCode(it.code) }
            .mapValues { (_, rows) ->
                rows.map { HavanaTime.localDateFor(Instant.ofEpochMilli(it.timestampEpochMillis)) }.distinct().size
            }
        return codes.all { (daysByCode[it] ?: 0) >= 2 }
    }

    private suspend fun enrichMissingDeltasFromRoom(
        incoming: List<RateEntry>,
        referenceTimestamp: ZonedDateTime
    ): List<RateEntry> {
        if (incoming.none { it.delta24h == null }) return incoming
        val prevDay = HavanaTime.localDateFor(referenceTimestamp.toInstant()).minusDays(1)
        val startMillis = HavanaTime.localDateTimeToInstant(prevDay.minusDays(1).atStartOfDay()).toEpochMilli()
        val endMillis = HavanaTime.localDateTimeToInstant(prevDay.plusDays(2).atStartOfDay()).toEpochMilli()
        val prevByCode = dao.getRecentEntriesOnce(startMillis)
            .filter { entity ->
                entity.timestampEpochMillis in startMillis until endMillis &&
                    entity.cup.isFinite() &&
                    entity.cup > 0.0 &&
                    HavanaTime.localDateFor(Instant.ofEpochMilli(entity.timestampEpochMillis)) == prevDay
            }
            .sortedWith(compareByDescending<RateEntryEntity> { sourcePrecedence(it.source) }
                .thenBy { it.timestampEpochMillis })
            .associateBy({ AlertCurrencies.normalizeCode(it.code) }, { it.cup })

        if (prevByCode.isEmpty()) return incoming
        return incoming.map { entry ->
            if (entry.delta24h != null) {
                entry
            } else {
                val prev = prevByCode[AlertCurrencies.normalizeCode(entry.code)]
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

    private suspend fun persistFormalOnly(
        workerFormal: WorkerFormalPayload?,
        bccState: BccFetchState,
        includeBcc: Boolean
    ): Boolean {
        val bccSnapshot = (bccState as? BccFetchState.Success)?.outcome?.snapshot
        val existingFormal = dao.getLatestFormalSnapshotOnce()?.formalRates.orEmpty()
        val nowInstant = Instant.ofEpochMilli(clockMillis())
        val combined = linkedMapOf<Pair<String, String>, BankRate>()
        fun accept(rate: BankRate) {
            if (!rate.buy.isFinite() || rate.buy <= 0 || !rate.sell.isFinite() || rate.sell <= 0) return
            if (RatesFreshnessPolicy.isFutureTimestamp(rate.timestamp.toInstant().toEpochMilli(), nowInstant.toEpochMilli())) return
            val key = rate.entity.uppercase() to AlertCurrencies.normalizeCode(rate.currency)
            val previous = combined[key]
            if (previous == null || !rate.timestamp.toInstant().isBefore(previous.timestamp.toInstant())) {
                combined[key] = rate.copy(currency = key.second)
            }
        }
        existingFormal.forEach { row ->
            val instant = Instant.ofEpochMilli(row.timestampEpochMillis)
            accept(BankRate(row.entity, row.currency, row.buy, row.buyDelta, row.sell, row.sellDelta,
                instant.atZone(HavanaTime.displayZoneFor(instant)), row.isApproximateTimestamp))
        }
        workerFormal?.rates.orEmpty().forEach(::accept)
        if (includeBcc) bccSnapshot?.formal.orEmpty().forEach(::accept)
        if (combined.isEmpty()) return false
        val rates = combined.values.toList()
        val formalTs = rates.maxByOrNull { it.timestamp.toInstant() }!!.timestamp
        val snapshotToSave = WebSnapshot(
            informal = emptyList(),
            formal = rates,
            source = if (bccSnapshot != null) DataSourceType.BCC else DataSourceType.API,
            informalTimestamp = formalTs,
            formalTimestamp = formalTs,
            isFormalApproximate = rates.any { it.isApproximateTimestamp },
            fetchedAt = nowInstant.atZone(HavanaTime.displayZoneFor(nowInstant))
        )
        var changed = false
        persistenceMutex.withLock {
            transactionRunner {
                changed = saveSnapshotIfChangedInternal(snapshotToSave).changed
                if (bccSnapshot != null && includeBcc) {
                    saveOfficialHistoryPointsInternal(
                        points = bccSnapshot.historicalOfficial,
                        referenceTime = bccSnapshot.formalTimestamp ?: bccSnapshot.fetchedAt
                    )
                }
            }
        }
        return changed
    }

    private suspend fun saveSnapshotWithBackfill(
        snapshot: WebSnapshot, recoverFromApproximate: Boolean = false
    ): SaveOutcome =
        persistenceMutex.withLock {
            var outcome = SaveOutcome(
                changed = false,
                metadataUpdated = false,
                acceptedInformal = false,
                acceptedFormal = false
            )
            transactionRunner {
                outcome = saveSnapshotIfChangedInternal(snapshot, recoverFromApproximate)
                saveInformalHistoryBackfillInternal(
                    points = snapshot.historicalInformal,
                    currentInformalTimestamp = snapshot.informalTimestamp
                )
                saveOfficialHistoryPointsInternal(
                    points = snapshot.historicalOfficial,
                    referenceTime = snapshot.formalTimestamp ?: snapshot.fetchedAt
                )
            }
            outcome
        }

    private suspend fun saveInformalHistoryBackfill(
        points: List<RateEntry>,
        currentInformalTimestamp: ZonedDateTime
    ) = persistenceMutex.withLock {
        transactionRunner {
            saveInformalHistoryBackfillInternal(points, currentInformalTimestamp)
        }
    }

    private suspend fun saveInformalHistoryBackfillInternal(
        points: List<RateEntry>,
        currentInformalTimestamp: ZonedDateTime
    ) {
        if (points.isEmpty()) return
        val currentMillis = currentInformalTimestamp.toInstant().toEpochMilli()
        val cutoffMillis = (currentMillis - INFORMAL_HISTORY_RETENTION_DAYS * MILLIS_PER_DAY).coerceAtLeast(0L)
        val existingEntries = dao.getRecentEntriesOnce(cutoffMillis)
        val bestExistingSources = existingEntries.groupBy { entry ->
            AlertCurrencies.normalizeCode(entry.code) to HavanaTime.localDateFor(Instant.ofEpochMilli(entry.timestampEpochMillis))
        }.mapValues { (_, entries) -> entries.minOf { sourcePrecedence(it.source) } }

        val currentLocalDate = HavanaTime.localDateFor(currentInformalTimestamp.toInstant())
        val candidates = points
            .filter { entry ->
                val millis = entry.timestamp.toInstant().toEpochMilli()
                val entryDate = HavanaTime.localDateFor(entry.timestamp.toInstant())
                entry.cup.isFinite() &&
                    entry.cup > 0.0 &&
                    millis in cutoffMillis until currentMillis &&
                    entryDate != currentLocalDate
            }
            // CEO-013: precedencia determinista por fuente y precisión antes de deduplicar por día
            .sortedWith(
                compareBy<RateEntry> { sourcePrecedence(it.source) }
                    .thenBy { if (it.isApproximateTimestamp) 1 else 0 }
                    .thenByDescending { it.timestamp.toInstant().toEpochMilli() }
            )
            .distinctBy {
                AlertCurrencies.normalizeCode(it.code) to HavanaTime.localDateFor(it.timestamp.toInstant())
            }
            .filter {
                val key = AlertCurrencies.normalizeCode(it.code) to HavanaTime.localDateFor(it.timestamp.toInstant())
                // Keep old observations intact but allow corrected data from a better source.
                val previousRank = bestExistingSources[key]
                previousRank == null || sourcePrecedence(it.source) < previousRank
            }

        if (candidates.isEmpty()) return

        val groupedByDay = candidates
            .groupBy { HavanaTime.localDateFor(it.timestamp.toInstant()) }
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
                    code = AlertCurrencies.normalizeCode(entry.code),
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

    private suspend fun saveOfficialHistoryPointsInternal(
        points: List<OfficialHistoryPoint>,
        referenceTime: ZonedDateTime
    ) {
        if (points.isEmpty()) return
        val maxAllowedMillis = clockMillis() + FUTURE_SKEW_GUARD_MILLIS
        val refMillis = referenceTime.toInstant().toEpochMilli()
        val cutoffMillis = (refMillis - HISTORICAL_RANGE_DAYS * MILLIS_PER_DAY).coerceAtLeast(0L)
        val existing = dao.getOfficialHistorySinceOnce(cutoffMillis)
        val bestExisting = existing.groupBy { pt ->
            Triple(AlertCurrencies.normalizeCode(pt.currency), pt.segment, HavanaTime.localDateFor(Instant.ofEpochMilli(pt.timestampEpochMillis)))
        }.mapValues { (_, rows) -> rows.minByOrNull { sourcePrecedence(it.source) }!! }

        val toInsert = points
            .filter {
                it.cup.isFinite() &&
                    it.cup > 0.0 &&
                    it.timestampEpochMillis in cutoffMillis..maxAllowedMillis
            }
            .sortedWith(
                compareBy<OfficialHistoryPoint> { sourcePrecedence(it.source) }
                    .thenByDescending { it.timestampEpochMillis }
            )
            .distinctBy { pt ->
                val day = HavanaTime.localDateFor(Instant.ofEpochMilli(pt.timestampEpochMillis))
                Triple(AlertCurrencies.normalizeCode(pt.currency), pt.segment, day)
            }
            .mapNotNull { pt ->
                val code = AlertCurrencies.normalizeCode(pt.currency)
                val day = HavanaTime.localDateFor(Instant.ofEpochMilli(pt.timestampEpochMillis))
                val key = Triple(code, pt.segment, day)
                val previous = bestExisting[key]
                if (previous != null && sourcePrecedence(pt.source) >= sourcePrecedence(previous.source)) return@mapNotNull null
                OfficialHistoryEntity(
                    id = previous?.id ?: 0L,
                    currency = code,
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

    private data class SaveOutcome(
        val changed: Boolean,
        val metadataUpdated: Boolean,
        val acceptedInformal: Boolean,
        val acceptedFormal: Boolean
    )

    internal suspend fun saveSnapshotIfChanged(snapshot: WebSnapshot): Boolean =
        persistenceMutex.withLock {
            val outcome = saveSnapshotIfChangedInternal(snapshot)
            outcome.changed || outcome.metadataUpdated
        }

    private suspend fun saveSnapshotIfChangedInternal(
        snapshot: WebSnapshot, recoverFromApproximate: Boolean = false
    ): SaveOutcome {
        val validInformal = snapshot.informal.filter { it.cup.isFinite() && it.cup > 0.0 }
            .distinctBy { AlertCurrencies.normalizeCode(it.code) }
        val validFormal = snapshot.formal.filter {
            it.buy.isFinite() && it.buy > 0.0 && it.sell.isFinite() && it.sell > 0.0 &&
                !RatesFreshnessPolicy.isFutureTimestamp(it.timestamp.toInstant().toEpochMilli(), clockMillis())
        }

        val latestInformal = dao.getLatestInformalSnapshotOnce()
        val latestFormal = dao.getLatestFormalSnapshotOnce()

        val informalMillis = snapshot.informalTimestamp.toInstant().toEpochMilli()
        val formalMillis = snapshot.formalTimestamp?.toInstant()?.toEpochMilli()
        val latestInformalMillis = latestInformal?.snapshot?.informalTimestampEpochMillis
        val latestFormalMillis = latestFormal?.snapshot?.formalTimestampEpochMillis

        // A recent, precise primary publication may supersede an estimated fallback
        // timestamp by at most 10 min. Exact newer rates remain protected.
        val stored = latestInformal?.snapshot
        val canRecover = recoverFromApproximate && snapshot.source == DataSourceType.API &&
            stored != null && stored.source == DataSourceType.CUBADIVISAS.id &&
            stored.isInformalApproximate && !snapshot.isInformalApproximate &&
            stored.informalTimestampEpochMillis - informalMillis in 1L..600_000L &&
            snapshot.fetchedAt.toInstant().toEpochMilli() >= stored.fetchedAtEpochMillis
        val informalOlderThanStored = latestInformalMillis != null && informalMillis < latestInformalMillis && !canRecover
        val formalOlderThanStored = formalMillis != null &&
            latestFormalMillis != null &&
            !RatesFreshnessPolicy.isFutureTimestamp(latestFormalMillis, clockMillis()) &&
            formalMillis < latestFormalMillis

        val informalChanged = validInformal.isNotEmpty() && !informalOlderThanStored &&
            (canRecover || (stored != null && stored.source != snapshot.source.id) ||
                hasInformalChanged(latest = latestInformal, incoming = validInformal))

        val formalChanged = validFormal.isNotEmpty() && !formalOlderThanStored && hasFormalChanged(
            latest = latestFormal,
            incoming = validFormal
        )

        // CEO-009: si los valores no cambiaron pero mejoró fecha/fuente/precisión, actualizar solo metadatos
        var metadataUpdated = false
        if (validInformal.isNotEmpty() && !informalOlderThanStored && !informalChanged && latestInformal != null) {
            val stored = latestInformal.snapshot
            val newerTimestamp = informalMillis > stored.informalTimestampEpochMillis
            val sameTsSourceChanged = informalMillis == stored.informalTimestampEpochMillis &&
                stored.source != snapshot.source.id
            val precisionImproved = stored.isInformalApproximate && !snapshot.isInformalApproximate
            if (newerTimestamp || sameTsSourceChanged || precisionImproved ||
                snapshot.fetchedAt.toInstant().toEpochMilli() > stored.fetchedAtEpochMillis) {
                dao.updateInformalSnapshotMetadata(
                    snapshotId = stored.id,
                    source = snapshot.source.id,
                    fetchedAtEpochMillis = snapshot.fetchedAt.toInstant().toEpochMilli(),
                    informalTimestampEpochMillis = maxOf(informalMillis, stored.informalTimestampEpochMillis),
                    isInformalApproximate = snapshot.isInformalApproximate
                )
                metadataUpdated = true
            }
        }

        val acceptedInformal = validInformal.isNotEmpty() && !informalOlderThanStored
        val acceptedFormal = validFormal.isNotEmpty() && !formalOlderThanStored

        if (!informalChanged && !formalChanged) {
            return SaveOutcome(
                changed = false,
                metadataUpdated = metadataUpdated,
                acceptedInformal = acceptedInformal,
                acceptedFormal = acceptedFormal
            )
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
                    code = AlertCurrencies.normalizeCode(entry.code),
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
        return SaveOutcome(
            changed = true,
            metadataUpdated = metadataUpdated,
            acceptedInformal = acceptedInformal,
            acceptedFormal = acceptedFormal
        )
    }

    private fun hasInformalChanged(
        latest: SnapshotWithRates?,
        incoming: List<RateEntry>
    ): Boolean {
        if (incoming.isEmpty()) return false
        if (latest == null) return true

        val latestSig = latest.informalRates
            .sortedBy { AlertCurrencies.normalizeCode(it.code) }
            .map { InformalKey(AlertCurrencies.normalizeCode(it.code), norm(it.cup), normNullable(it.delta24h)) }
        val incomingSig = incoming
            .sortedBy { AlertCurrencies.normalizeCode(it.code) }
            .map { InformalKey(AlertCurrencies.normalizeCode(it.code), norm(it.cup), normNullable(it.delta24h)) }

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

        return latestSig != incomingSig ||
            latest.formalRates.associate { (it.entity to it.currency) to (it.timestampEpochMillis to it.isApproximateTimestamp) } !=
            incoming.associate { (it.entity to it.currency) to (it.timestamp.toInstant().toEpochMilli() to it.isApproximateTimestamp) }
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

    /** Retain all raw rows in Room; only the best source for each currency/day is projected.
     * Intraday observations from the winning source remain available. */
    private fun preferredHistoryRows(rows: List<RateEntryEntity>): List<RateEntryEntity> =
        rows.groupBy { row ->
            AlertCurrencies.normalizeCode(row.code) to
                HavanaTime.localDateFor(Instant.ofEpochMilli(row.timestampEpochMillis))
        }.values.flatMap { dayRows ->
            val bestRank = dayRows.minOf { sourcePrecedence(it.source) }
            dayRows.filter { sourcePrecedence(it.source) == bestRank }
                .groupBy { it.timestampEpochMillis }
                .values.map { sameInstant ->
                    sameInstant.minWith(compareBy<RateEntryEntity> { it.isApproximateTimestamp }
                        .thenByDescending { it.id })
                }
        }.sortedWith(compareBy<RateEntryEntity> { it.timestampEpochMillis }.thenBy { it.id })

    private fun sourcePrecedence(sourceId: String): Int = when (DataSourceType.fromId(sourceId)) {
        DataSourceType.API -> 0
        DataSourceType.BCC -> 1
        DataSourceType.CUBADIVISAS -> 2
        DataSourceType.TELEGRAM -> 3
        DataSourceType.WEB -> 4
        DataSourceType.CACHE -> 5
    }

    companion object {
        const val HISTORICAL_RANGE_DAYS = 30
        const val INFORMAL_HISTORY_RETENTION_DAYS = 365L
        private const val HISTORY_PARTIAL_RETRY_MILLIS = 30L * 60L * 1000L
        private const val HISTORY_SYNC_COOLDOWN_MILLIS = 6L * 60L * 60L * 1000L
        private const val FUTURE_SKEW_GUARD_MILLIS = 2L * 60L * 60L * 1000L
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
        private val FORMAL_CURRENCY_ORDER = listOf(
            "USD", "EUR", "CAD", "GBP", "MLC", "MXN", "CHF", "AUD", "RUB", "CNY", "JPY", "DKK", "NOK", "SEK"
        )
    }
}
