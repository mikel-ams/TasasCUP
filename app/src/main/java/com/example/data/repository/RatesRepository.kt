package com.example.data.repository

import com.example.data.local.db.BankRateEntity
import com.example.data.local.db.OfficialHistoryEntity
import com.example.data.local.db.RateEntryEntity
import com.example.data.local.db.RateSnapshotEntity
import com.example.data.local.db.SnapshotWithRates
import com.example.data.local.db.TasasDao
import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.remote.parser.BccRatesParser
import com.example.data.remote.parser.ElToqueWebParser
import com.example.data.remote.source.BccRatesDataSource
import com.example.data.remote.source.CubaDivisasDataSource
import com.example.data.remote.source.ElToqueApiDataSource
import com.example.data.remote.source.TelegramScraperDataSource
import com.example.data.remote.source.WebScraperDataSource
import com.example.domain.model.BankRate
import com.example.domain.model.DataSourceType
import com.example.domain.model.FetchOutcome
import com.example.domain.model.OfficialHistoryPoint
import com.example.domain.model.RateEntry
import com.example.domain.model.RateHistoryPoint
import com.example.domain.model.RatesDataSource
import com.example.domain.model.SyncSourcePreference
import com.example.domain.model.WebSnapshot
import com.example.notifications.NoOpRateAlertNotifier
import com.example.notifications.RateAlertEvaluator
import com.example.notifications.RateAlertNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
    val lastFetchedAt: ZonedDateTime? = null
)

sealed interface SyncResult {
    data class Updated(val source: DataSourceType, val usedFallback: Boolean = false) : SyncResult
    data object UpToDate : SyncResult
    data class Failure(val message: String, val hasCachedData: Boolean) : SyncResult
}

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class RatesRepository(
    private val dao: TasasDao,
    private val preferencesStore: UserPreferencesStore,
    private val webDataSource: RatesDataSource,
    private val cubaDivisasDataSource: RatesDataSource,
    private val telegramDataSource: RatesDataSource,
    private val apiDataSource: RatesDataSource,
    private val bccDataSource: RatesDataSource?,
    private val widgetUpdater: WidgetUpdater,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val rateAlertNotifier: RateAlertNotifier = NoOpRateAlertNotifier
) {
    /**
     * Constructor de compatibilidad para pruebas existentes que no inyectan CubaDivisas o BCC.
     */
    constructor(
        dao: TasasDao,
        preferencesStore: UserPreferencesStore,
        webDataSource: RatesDataSource,
        telegramDataSource: RatesDataSource,
        apiDataSource: RatesDataSource,
        widgetUpdater: WidgetUpdater,
        clockMillis: () -> Long = { System.currentTimeMillis() },
        rateAlertNotifier: RateAlertNotifier = NoOpRateAlertNotifier
    ) : this(
        dao = dao,
        preferencesStore = preferencesStore,
        webDataSource = webDataSource,
        cubaDivisasDataSource = UnavailableCubaDivisasSource,
        telegramDataSource = telegramDataSource,
        apiDataSource = apiDataSource,
        bccDataSource = null,
        widgetUpdater = widgetUpdater,
        clockMillis = clockMillis,
        rateAlertNotifier = rateAlertNotifier
    )

    @Inject
    constructor(
        dao: TasasDao,
        preferencesStore: UserPreferencesStore,
        webDataSource: WebScraperDataSource,
        cubaDivisasDataSource: CubaDivisasDataSource,
        telegramDataSource: TelegramScraperDataSource,
        apiDataSource: ElToqueApiDataSource,
        bccDataSource: BccRatesDataSource,
        widgetUpdater: WidgetUpdater,
        rateAlertNotifier: RateAlertNotifier
    ) : this(
        dao = dao,
        preferencesStore = preferencesStore,
        webDataSource = webDataSource as RatesDataSource,
        cubaDivisasDataSource = cubaDivisasDataSource as RatesDataSource,
        telegramDataSource = telegramDataSource as RatesDataSource,
        apiDataSource = apiDataSource as RatesDataSource,
        bccDataSource = bccDataSource as RatesDataSource,
        widgetUpdater = widgetUpdater,
        rateAlertNotifier = rateAlertNotifier
    )

    private val syncMutex = Mutex()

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
                RateEntry(
                    code = entity.code,
                    name = entity.name,
                    cup = entity.cup,
                    delta24h = entity.delta24h,
                    timestamp = Instant.ofEpochMilli(entity.timestampEpochMillis)
                        .atZone(ElToqueWebParser.HAVANA),
                    source = entity.source,
                    historicalMinCup = historicalRange?.first,
                    historicalMaxCup = historicalRange?.second,
                    historicalRangeDays = HISTORICAL_RANGE_DAYS,
                    isApproximateTimestamp = entity.isApproximateTimestamp
                )
            }

            val formalList = formalSnap?.formalRates.orEmpty()
                .map { entity ->
                    BankRate(
                        entity = entity.entity,
                        currency = entity.currency,
                        buy = entity.buy,
                        buyDelta = entity.buyDelta,
                        sell = entity.sell,
                        sellDelta = entity.sellDelta,
                        timestamp = Instant.ofEpochMilli(entity.timestampEpochMillis)
                            .atZone(ElToqueWebParser.HAVANA),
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
                Instant.ofEpochMilli(it).atZone(ElToqueWebParser.HAVANA)
            }
            val formalTs = formalSnap?.snapshot?.formalTimestampEpochMillis?.let {
                Instant.ofEpochMilli(it).atZone(ElToqueWebParser.HAVANA)
            }
            val latestFetchedMillis = listOfNotNull(
                informalSnap?.snapshot?.fetchedAtEpochMillis,
                formalSnap?.snapshot?.fetchedAtEpochMillis,
                prefs.lastSyncAttemptEpochMillis
            ).maxOrNull()
            val lastFetchedAt = latestFetchedMillis?.let {
                Instant.ofEpochMilli(it).atZone(ElToqueWebParser.HAVANA)
            }

            RatesBundle(
                informal = informalList,
                formal = formalList,
                informalSource = informalSnap?.snapshot?.source?.let(DataSourceType::fromId)
                    ?: DataSourceType.CACHE,
                informalTimestamp = informalTs,
                formalTimestamp = formalTs,
                isInformalApproximate = informalSnap?.snapshot?.isInformalApproximate ?: false,
                isFormalApproximate = formalSnap?.snapshot?.isFormalApproximate ?: false,
                lastFetchedAt = lastFetchedAt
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
        val prefs = preferencesStore.getPreferencesOnce()
        val hasCached = dao.getLatestInformalSnapshotOnce() != null

        // 1. Obtener tasas oficiales del BCC (si está habilitado) de forma aislada para no bloquear lo informal
        val bccSyncState = if (prefs.includeBccOfficial && bccDataSource != null) {
            fetchBccOutcome(forceRefresh = forceRefresh)
        } else {
            BccFetchState.Skipped
        }

        // 2. Ejecutar la cadena informal preferida
        val informalResult = when (prefs.syncSourcePreference) {
            SyncSourcePreference.AUTO_WEB_FIRST ->
                syncAutoChain(forceRefresh, hasCached, bccSyncState)
            SyncSourcePreference.ELTOQUE_WEB ->
                syncElToqueWebOnly(forceRefresh, hasCached, bccSyncState)
            SyncSourcePreference.CUBADIVISAS ->
                syncCubaDivisasOnly(forceRefresh, hasCached, bccSyncState)
            SyncSourcePreference.TELEGRAM_ONLY ->
                syncTelegramOnly(forceRefresh, hasCached, bccSyncState)
            SyncSourcePreference.API_KEY ->
                syncApiWithFallback(forceRefresh, hasCached, bccSyncState)
        }

        // 3. Si BCC devolvió datos frescos pero el canal informal terminó en UpToDate (ej. 304),
        // persistir igualmente BCC combinado con los bancos comerciales existentes.
        if (informalResult is SyncResult.UpToDate && bccSyncState is BccFetchState.Success) {
            val savedBcc = runSuspendCatching {
                persistBccOnlyWithExistingCommercial(bccSyncState.outcome.snapshot)
            }
            if (savedBcc.isSuccess) {
                preferencesStore.updateBccCacheHeaders(
                    etag = bccSyncState.outcome.etag,
                    lastModified = bccSyncState.outcome.lastModified,
                    attemptMillis = clockMillis()
                )
                updateWidgetsSafely()
                return@withLock SyncResult.Updated(DataSourceType.BCC, usedFallback = false)
            }
        }

        return@withLock informalResult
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

    private suspend fun syncAutoChain(
        forceRefresh: Boolean,
        hasCached: Boolean,
        bccState: BccFetchState
    ): SyncResult {
        val errors = mutableListOf<String>()

        // Paso 1: elTOQUE Web
        val webOutcome = runSuspendCatching { webDataSource.fetchLatest(forceRefresh = forceRefresh) }
        if (webOutcome.isSuccess) {
            val handled = handleConditionalWebOutcome(
                outcome = webOutcome.getOrThrow(),
                sourceType = DataSourceType.WEB,
                hasCached = hasCached,
                allow304Retry = !forceRefresh,
                usedFallback = false,
                bccState = bccState,
                retryFetch = { webDataSource.fetchLatest(forceRefresh = true) },
                clearHeaders = { preferencesStore.clearWebCacheHeaders() },
                saveHeaders = { etag, lm, now -> preferencesStore.updateWebCacheHeaders(etag, lm, now) },
                hasCompatibleCache = { hasCompatibleCacheFor(DataSourceType.WEB) }
            )
            if (handled != null) return handled
            errors += "HTTP 304 sin caché web válida en elTOQUE"
        } else {
            errors += webOutcome.exceptionOrNull()?.localizedMessage ?: "Error elTOQUE Web"
        }

        // Paso 2: Respaldo CubaDivisas (cubadivisas.com)
        val cubaOutcome = runSuspendCatching { cubaDivisasDataSource.fetchLatest(forceRefresh = true) }
        if (cubaOutcome.isSuccess) {
            val handled = handleConditionalWebOutcome(
                outcome = cubaOutcome.getOrThrow(),
                sourceType = DataSourceType.CUBADIVISAS,
                hasCached = hasCached,
                allow304Retry = false,
                usedFallback = true,
                bccState = bccState,
                retryFetch = { cubaDivisasDataSource.fetchLatest(forceRefresh = true) },
                clearHeaders = { preferencesStore.clearCubaDivisasCacheHeaders() },
                saveHeaders = { etag, lm, now ->
                    preferencesStore.updateCubaDivisasCacheHeaders(etag, lm, now)
                },
                hasCompatibleCache = { hasCompatibleCacheFor(DataSourceType.CUBADIVISAS) }
            )
            if (handled != null) return handled
        } else {
            errors += cubaOutcome.exceptionOrNull()?.localizedMessage ?: "Error CubaDivisas"
        }

        // Paso 3: Respaldo Telegram (@eltoque_oficial)
        val tgOutcome = runSuspendCatching { telegramDataSource.fetchLatest(forceRefresh = true) }
        return if (tgOutcome.isSuccess) {
            persistInformalOutcome(
                outcome = tgOutcome.getOrThrow(),
                sourceType = DataSourceType.TELEGRAM,
                usedFallback = true,
                hasCached = hasCached,
                bccState = bccState
            )
        } else {
            errors += tgOutcome.exceptionOrNull()?.localizedMessage ?: "Error Telegram"
            SyncResult.Failure(errors.joinToString(" · "), hasCachedData = hasCached)
        }
    }

    private suspend fun syncElToqueWebOnly(
        forceRefresh: Boolean,
        hasCached: Boolean,
        bccState: BccFetchState
    ): SyncResult {
        val webOutcome = runSuspendCatching { webDataSource.fetchLatest(forceRefresh = forceRefresh) }
        if (webOutcome.isFailure) {
            return SyncResult.Failure(
                message = webOutcome.exceptionOrNull()?.localizedMessage ?: "Error elTOQUE Web",
                hasCachedData = hasCached
            )
        }
        return handleConditionalWebOutcome(
            outcome = webOutcome.getOrThrow(),
            sourceType = DataSourceType.WEB,
            hasCached = hasCached,
            allow304Retry = !forceRefresh,
            usedFallback = false,
            bccState = bccState,
            retryFetch = { webDataSource.fetchLatest(forceRefresh = true) },
            clearHeaders = { preferencesStore.clearWebCacheHeaders() },
            saveHeaders = { etag, lm, now -> preferencesStore.updateWebCacheHeaders(etag, lm, now) },
            hasCompatibleCache = { hasCompatibleCacheFor(DataSourceType.WEB) }
        ) ?: SyncResult.Failure("HTTP 304 sin caché local de elTOQUE", hasCachedData = hasCached)
    }

    private suspend fun syncCubaDivisasOnly(
        forceRefresh: Boolean,
        hasCached: Boolean,
        bccState: BccFetchState
    ): SyncResult {
        val outcome = runSuspendCatching { cubaDivisasDataSource.fetchLatest(forceRefresh = forceRefresh) }
        if (outcome.isFailure) {
            return SyncResult.Failure(
                message = outcome.exceptionOrNull()?.localizedMessage ?: "Error al leer cubadivisas.com",
                hasCachedData = hasCached
            )
        }
        return handleConditionalWebOutcome(
            outcome = outcome.getOrThrow(),
            sourceType = DataSourceType.CUBADIVISAS,
            hasCached = hasCached,
            allow304Retry = !forceRefresh,
            usedFallback = false,
            bccState = bccState,
            retryFetch = { cubaDivisasDataSource.fetchLatest(forceRefresh = true) },
            clearHeaders = { preferencesStore.clearCubaDivisasCacheHeaders() },
            saveHeaders = { etag, lm, now ->
                preferencesStore.updateCubaDivisasCacheHeaders(etag, lm, now)
            },
            hasCompatibleCache = { hasCompatibleCacheFor(DataSourceType.CUBADIVISAS) }
        ) ?: SyncResult.Failure("HTTP 304 sin caché local de CubaDivisas", hasCachedData = hasCached)
    }

    private suspend fun syncTelegramOnly(
        forceRefresh: Boolean,
        hasCached: Boolean,
        bccState: BccFetchState
    ): SyncResult {
        val tgOutcome = runSuspendCatching { telegramDataSource.fetchLatest(forceRefresh) }
        return if (tgOutcome.isSuccess) {
            persistInformalOutcome(
                outcome = tgOutcome.getOrThrow(),
                sourceType = DataSourceType.TELEGRAM,
                usedFallback = false,
                hasCached = hasCached,
                bccState = bccState
            )
        } else {
            SyncResult.Failure(
                tgOutcome.exceptionOrNull()?.localizedMessage ?: "Error al leer Telegram",
                hasCachedData = hasCached
            )
        }
    }

    private suspend fun syncApiWithFallback(
        forceRefresh: Boolean,
        hasCached: Boolean,
        bccState: BccFetchState
    ): SyncResult {
        val apiOutcome = runSuspendCatching { apiDataSource.fetchLatest(forceRefresh) }
        if (apiOutcome.isSuccess) {
            return persistInformalOutcome(
                outcome = apiOutcome.getOrThrow(),
                sourceType = DataSourceType.API,
                usedFallback = false,
                hasCached = hasCached,
                bccState = bccState
            )
        }
        return syncAutoChain(forceRefresh, hasCached, bccState)
    }

    private suspend fun handleConditionalWebOutcome(
        outcome: FetchOutcome,
        sourceType: DataSourceType,
        hasCached: Boolean,
        allow304Retry: Boolean,
        usedFallback: Boolean,
        bccState: BccFetchState,
        retryFetch: suspend () -> FetchOutcome,
        clearHeaders: suspend () -> Unit,
        saveHeaders: suspend (etag: String?, lastModified: String?, attemptMillis: Long) -> Unit,
        hasCompatibleCache: suspend () -> Boolean
    ): SyncResult? = when (outcome) {
        is FetchOutcome.NotModified -> {
            if (hasCompatibleCache()) {
                preferencesStore.recordSyncAttempt(clockMillis())
                SyncResult.UpToDate
            } else if (allow304Retry) {
                clearHeaders()
                val retryOutcome = runSuspendCatching { retryFetch() }
                if (retryOutcome.isSuccess) {
                    handleConditionalWebOutcome(
                        outcome = retryOutcome.getOrThrow(),
                        sourceType = sourceType,
                        hasCached = hasCached,
                        allow304Retry = false,
                        usedFallback = usedFallback,
                        bccState = bccState,
                        retryFetch = retryFetch,
                        clearHeaders = clearHeaders,
                        saveHeaders = saveHeaders,
                        hasCompatibleCache = hasCompatibleCache
                    )
                } else {
                    null
                }
            } else {
                null
            }
        }
        is FetchOutcome.Success -> {
            val merged = mergeFormalAndBccIntoSnapshot(outcome.snapshot, bccState)
            val persistResult = runSuspendCatching {
                saveSnapshotWithBackfill(merged)
            }
            if (persistResult.isFailure) {
                return SyncResult.Failure(
                    message = "Error al guardar los datos locales",
                    hasCachedData = hasCached
                )
            }
            val now = clockMillis()
            saveHeaders(outcome.etag, outcome.lastModified, now)
            if (bccState is BccFetchState.Success) {
                preferencesStore.updateBccCacheHeaders(
                    etag = bccState.outcome.etag,
                    lastModified = bccState.outcome.lastModified,
                    attemptMillis = now
                )
            }
            evaluateAndNotifyAlertsSafely(merged.informal)
            updateWidgetsSafely()
            SyncResult.Updated(merged.source, usedFallback = usedFallback)
        }
    }

    private suspend fun persistInformalOutcome(
        outcome: FetchOutcome,
        sourceType: DataSourceType,
        usedFallback: Boolean,
        hasCached: Boolean,
        bccState: BccFetchState
    ): SyncResult = when (outcome) {
        is FetchOutcome.NotModified -> {
            preferencesStore.recordSyncAttempt(clockMillis())
            SyncResult.UpToDate
        }
        is FetchOutcome.Success -> {
            val merged = mergeFormalAndBccIntoSnapshot(outcome.snapshot, bccState)
            val saved = runSuspendCatching { saveSnapshotWithBackfill(merged) }
            if (saved.isFailure) {
                return SyncResult.Failure(
                    message = "Error al guardar los datos locales",
                    hasCachedData = hasCached
                )
            }
            val now = clockMillis()
            preferencesStore.recordSyncAttempt(now)
            if (bccState is BccFetchState.Success) {
                preferencesStore.updateBccCacheHeaders(
                    etag = bccState.outcome.etag,
                    lastModified = bccState.outcome.lastModified,
                    attemptMillis = now
                )
            }
            evaluateAndNotifyAlertsSafely(merged.informal)
            updateWidgetsSafely()
            SyncResult.Updated(sourceType, usedFallback = usedFallback)
        }
    }

    private suspend fun hasCompatibleCacheFor(sourceType: DataSourceType): Boolean {
        val latest = dao.getLatestInformalSnapshotOnce() ?: return false
        return latest.snapshot.source == sourceType.id && latest.informalRates.isNotEmpty()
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
            // Si BCC devolvió 304 NotModified o falló transitoriamente, conservar los registros
            // vigentes del BCC ya guardados en Room cuando llegan bancos comerciales nuevos.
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
                            .atZone(ElToqueWebParser.HAVANA),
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
                            .atZone(ElToqueWebParser.HAVANA),
                        isApproximateTimestamp = entity.isApproximateTimestamp
                    )
                }
        } else {
            informalSnapshot.formal.filterNot { it.entity.startsWith(BccRatesParser.BCC_ENTITY_PREFIX) }
        }

        val combinedFormal = bccRates + preservedCommercial
        val existingBccTs = existingFormalSnap?.snapshot?.formalTimestampEpochMillis?.let {
            Instant.ofEpochMilli(it).atZone(ElToqueWebParser.HAVANA)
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

    private suspend fun persistBccOnlyWithExistingCommercial(bccSnapshot: WebSnapshot) {
        val existingFormal = dao.getLatestFormalSnapshotOnce()?.formalRates.orEmpty()
        val preservedCommercial = existingFormal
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
                        .atZone(ElToqueWebParser.HAVANA),
                    isApproximateTimestamp = entity.isApproximateTimestamp
                )
            }
        val combinedFormal = bccSnapshot.formal + preservedCommercial
        val snapshotToSave = bccSnapshot.copy(
            informal = emptyList(),
            formal = combinedFormal
        )
        saveSnapshotIfChanged(snapshotToSave)
        saveOfficialHistoryPoints(bccSnapshot.historicalOfficial, bccSnapshot.formalTimestamp ?: bccSnapshot.fetchedAt)
    }

    private suspend fun saveSnapshotWithBackfill(snapshot: WebSnapshot): Boolean {
        val changed = saveSnapshotIfChanged(snapshot)
        saveInformalHistoryBackfill(
            points = snapshot.historicalInformal,
            currentInformalTimestamp = snapshot.informalTimestamp
        )
        saveOfficialHistoryPoints(
            points = snapshot.historicalOfficial,
            referenceTime = snapshot.formalTimestamp ?: snapshot.fetchedAt
        )
        return changed
    }

    private suspend fun saveInformalHistoryBackfill(
        points: List<RateEntry>,
        currentInformalTimestamp: ZonedDateTime
    ) {
        if (points.isEmpty()) return
        val currentMillis = currentInformalTimestamp.toInstant().toEpochMilli()
        val cutoffMillis = (currentMillis - HISTORICAL_RANGE_DAYS * MILLIS_PER_DAY).coerceAtLeast(0L)
        val existingEntries = dao.getRecentEntriesOnce(cutoffMillis)
        val existingKeys = existingEntries.mapTo(mutableSetOf()) { entry ->
            val date = Instant.ofEpochMilli(entry.timestampEpochMillis)
                .atZone(ElToqueWebParser.HAVANA)
                .toLocalDate()
            entry.code.uppercase() to date
        }

        val currentLocalDate = currentInformalTimestamp.toLocalDate()
        val candidates = points
            .filter { entry ->
                val millis = entry.timestamp.toInstant().toEpochMilli()
                entry.cup.isFinite() &&
                    entry.cup > 0.0 &&
                    millis in cutoffMillis until currentMillis &&
                    entry.timestamp.toLocalDate() != currentLocalDate
            }
            .distinctBy { it.code.uppercase() to it.timestamp.toLocalDate() }
            .filter { (it.code.uppercase() to it.timestamp.toLocalDate()) !in existingKeys }

        if (candidates.isEmpty()) return

        val groupedByDay = candidates
            .groupBy { it.timestamp.toLocalDate() }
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
    ) {
        if (points.isEmpty()) return
        val refMillis = referenceTime.toInstant().toEpochMilli()
        val cutoffMillis = (refMillis - HISTORICAL_RANGE_DAYS * MILLIS_PER_DAY).coerceAtLeast(0L)
        val existing = dao.getOfficialHistorySinceOnce(cutoffMillis)
        val existingKeys = existing.mapTo(mutableSetOf()) { pt ->
            val day = Instant.ofEpochMilli(pt.timestampEpochMillis)
                .atZone(ElToqueWebParser.HAVANA)
                .toLocalDate()
            Triple(pt.currency.uppercase(), pt.segment, day)
        }

        val toInsert = points
            .filter { it.cup.isFinite() && it.cup > 0.0 && it.timestampEpochMillis >= cutoffMillis }
            .distinctBy { pt ->
                val day = Instant.ofEpochMilli(pt.timestampEpochMillis)
                    .atZone(ElToqueWebParser.HAVANA)
                    .toLocalDate()
                Triple(pt.currency.uppercase(), pt.segment, day)
            }
            .mapNotNull { pt ->
                val day = Instant.ofEpochMilli(pt.timestampEpochMillis)
                    .atZone(ElToqueWebParser.HAVANA)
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

    private suspend fun evaluateAndNotifyAlertsSafely(informalRates: List<RateEntry>) {
        if (informalRates.isEmpty()) return
        try {
            val prefs = preferencesStore.getPreferencesOnce()
            val evaluation = RateAlertEvaluator.evaluate(informalRates, prefs)
            if (evaluation.updatedTriggeredCodes != prefs.triggeredAlertCurrencies) {
                preferencesStore.setTriggeredAlertCurrencies(evaluation.updatedTriggeredCodes)
            }
            if (evaluation.alertsToFire.isNotEmpty()) {
                rateAlertNotifier.notifyAlerts(evaluation.alertsToFire)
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

    internal suspend fun saveSnapshotIfChanged(snapshot: WebSnapshot): Boolean {
        val validInformal = snapshot.informal.filter { it.cup.isFinite() && it.cup > 0.0 }
        val validFormal = snapshot.formal.filter {
            it.buy.isFinite() && it.buy > 0.0 && it.sell.isFinite() && it.sell > 0.0
        }

        val latestInformal = dao.getLatestInformalSnapshotOnce()
        val latestFormal = dao.getLatestFormalSnapshotOnce()

        val informalMillis = snapshot.informalTimestamp.toInstant().toEpochMilli()
        val formalMillis = snapshot.formalTimestamp?.toInstant()?.toEpochMilli()

        val informalChanged = hasInformalChanged(
            latest = latestInformal,
            incoming = validInformal
        )

        val formalChanged = hasFormalChanged(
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
        // Si una fuente (ej. Telegram o API) no trae mercado bancario, conservar el último válido.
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

    private object UnavailableCubaDivisasSource : RatesDataSource {
        override val sourceType: DataSourceType = DataSourceType.CUBADIVISAS
        override suspend fun fetchLatest(forceRefresh: Boolean): FetchOutcome {
            throw IOException("CubaDivisas no configurado")
        }
    }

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
        private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
        private val FORMAL_CURRENCY_ORDER = listOf(
            "USD", "EUR", "CAD", "GBP", "MLC", "MXN", "CHF", "AUD", "RUB", "CNY", "JPY", "DKK", "NOK", "SEK"
        )
    }
}
