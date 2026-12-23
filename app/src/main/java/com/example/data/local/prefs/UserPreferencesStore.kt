package com.example.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AlertCurrencies
import com.example.domain.model.ApiDataStatus
import com.example.domain.model.AppAccentPalette
import com.example.domain.model.RateAlertRule
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tasascup_prefs")

@Singleton
class UserPreferencesStore(
    private val dataStore: DataStore<Preferences>
) {
    @Inject
    constructor(
        @ApplicationContext context: Context
    ) : this(context.dataStore)

    private object Keys {
        val PRIMARY_CURRENCY = stringPreferencesKey("primary_currency")
        val SYNC_INTERVAL_MINUTES = intPreferencesKey("sync_interval_minutes")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val SNOWFALL_ENABLED = booleanPreferencesKey("snowfall_enabled")
        val INCLUDE_BCC_OFFICIAL = booleanPreferencesKey("include_bcc_official")
        val LEGACY_EL_TOQUE_API_KEY = stringPreferencesKey("el_toque_api_key")
        val CUBADIVISAS_ETAG = stringPreferencesKey("cubadivisas_etag")
        val CUBADIVISAS_LAST_MODIFIED = stringPreferencesKey("cubadivisas_last_modified")
        val BCC_ETAG = stringPreferencesKey("bcc_etag")
        val BCC_LAST_MODIFIED = stringPreferencesKey("bcc_last_modified")
        val LAST_WEB_SYNC_ATTEMPT = longPreferencesKey("last_web_sync_attempt")
        val WIDGET_LOADING = booleanPreferencesKey("widget_loading")
        val WIDGET_LOADING_STARTED_AT = longPreferencesKey("widget_loading_started_at")
        val RATE_ALERTS_ENABLED = booleanPreferencesKey("rate_alerts_enabled")
        val ALERT_TRIGGERED_CODES = stringSetPreferencesKey("alert_triggered_codes")
        val SECONDARY_ALERT_CURRENCY = stringPreferencesKey("secondary_alert_currency")
        val ALERT_MONITORED_CODES = stringSetPreferencesKey("alert_monitored_codes")

        // Estado interno de la API pública (sin secretos ni credenciales)
        val WORKER_STATUS = stringPreferencesKey("worker_status")
        val WORKER_STALE = booleanPreferencesKey("worker_stale")
        val WORKER_LAST_ERROR = stringPreferencesKey("worker_last_error")
        val WORKER_LAST_SUCCESSFUL_FETCH = longPreferencesKey("worker_last_successful_fetch")
        val WORKER_REFRESH_INTERVAL_SECONDS = intPreferencesKey("worker_refresh_interval_seconds")
        val WORKER_LAST_HISTORY_SYNC = longPreferencesKey("worker_last_history_sync")
        val WORKER_AVAILABLE_HISTORY_DAYS = intPreferencesKey("worker_available_history_days")
        val WORKER_REQUESTED_HISTORY_DAYS = intPreferencesKey("worker_requested_history_days")

        fun alertEnabledKey(code: String) =
            booleanPreferencesKey("rate_alert_enabled_${code.lowercase()}")

        fun alertThresholdKey(code: String) =
            doublePreferencesKey("rate_alert_threshold_${code.lowercase()}")

        fun alertInclusiveKey(code: String) =
            booleanPreferencesKey("rate_alert_inclusive_${code.lowercase()}")

        fun alertRiseEnabledKey(code: String) =
            booleanPreferencesKey("rate_alert_rise_enabled_${code.lowercase()}")

        fun alertRiseAmountKey(code: String) =
            doublePreferencesKey("rate_alert_rise_amount_${code.lowercase()}")

        fun alertBaselineKey(code: String) =
            doublePreferencesKey("rate_alert_baseline_${code.lowercase()}")
    }

    private val cleanupMutex = Mutex()
    private var legacyKeyPurged = false

    val preferencesFlow: Flow<UserPreferences> = dataStore.data.map { prefs ->
        val primaryCurrency = AlertCurrencies.normalizeCode(prefs[Keys.PRIMARY_CURRENCY] ?: "USD")
        val storedSecondary = prefs[Keys.SECONDARY_ALERT_CURRENCY]?.let(AlertCurrencies::normalizeCode)
        val secondaryCurrency = when {
            !storedSecondary.isNullOrBlank() && storedSecondary != primaryCurrency -> storedSecondary
            primaryCurrency == "EUR" -> "USD"
            else -> "EUR"
        }
        val monitoredCodes = (
            AlertCurrencies.SUPPORTED +
                listOf(primaryCurrency, secondaryCurrency) +
                (prefs[Keys.ALERT_MONITORED_CODES].orEmpty().map(AlertCurrencies::normalizeCode))
            ).distinct()
        val alertRules = monitoredCodes.associateWith { code ->
            RateAlertRule(
                code = code,
                enabled = prefs[Keys.alertEnabledKey(code)] ?: false,
                thresholdCup = prefs[Keys.alertThresholdKey(code)]?.takeIf { it.isFinite() && it > 0.0 },
                inclusiveThreshold = prefs[Keys.alertInclusiveKey(code)] ?: false,
                riseEnabled = prefs[Keys.alertRiseEnabledKey(code)] ?: false,
                riseAmountCup = prefs[Keys.alertRiseAmountKey(code)]?.takeIf { it.isFinite() && it > 0.0 },
                baselineCup = prefs[Keys.alertBaselineKey(code)]?.takeIf { it.isFinite() && it > 0.0 }
            )
        }
        UserPreferences(
            primaryCurrency = primaryCurrency,
            secondaryAlertCurrency = secondaryCurrency,
            syncIntervalMinutes = prefs[Keys.SYNC_INTERVAL_MINUTES] ?: 30,
            themeMode = ThemeMode.fromId(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.id),
            accentPalette = AppAccentPalette.fromId(
                prefs[Keys.ACCENT_PALETTE] ?: AppAccentPalette.CARIBE_TEAL.id
            ),
            useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: false,
            snowfallEnabled = prefs[Keys.SNOWFALL_ENABLED] ?: true,
            includeBccOfficial = prefs[Keys.INCLUDE_BCC_OFFICIAL] ?: true,
            cubaDivisasEtag = prefs[Keys.CUBADIVISAS_ETAG],
            cubaDivisasLastModified = prefs[Keys.CUBADIVISAS_LAST_MODIFIED],
            bccEtag = prefs[Keys.BCC_ETAG],
            bccLastModified = prefs[Keys.BCC_LAST_MODIFIED],
            lastSyncAttemptEpochMillis = prefs[Keys.LAST_WEB_SYNC_ATTEMPT],
            rateAlertsEnabled = prefs[Keys.RATE_ALERTS_ENABLED] ?: false,
            rateAlertRules = alertRules,
            triggeredAlertCurrencies = prefs[Keys.ALERT_TRIGGERED_CODES] ?: emptySet(),
            workerStatus = ApiDataStatus.fromWire(prefs[Keys.WORKER_STATUS]),
            workerStale = prefs[Keys.WORKER_STALE] ?: false,
            workerLastError = prefs[Keys.WORKER_LAST_ERROR],
            workerLastSuccessfulFetchMillis = prefs[Keys.WORKER_LAST_SUCCESSFUL_FETCH],
            workerRefreshIntervalSeconds = prefs[Keys.WORKER_REFRESH_INTERVAL_SECONDS] ?: 1200,
            workerLastHistorySyncMillis = prefs[Keys.WORKER_LAST_HISTORY_SYNC],
            workerAvailableHistoryDays = prefs[Keys.WORKER_AVAILABLE_HISTORY_DAYS],
            workerRequestedHistoryDays = prefs[Keys.WORKER_REQUESTED_HISTORY_DAYS]
        )
    }

    val isWidgetLoadingFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        val loading = prefs[Keys.WIDGET_LOADING] ?: false
        if (!loading) return@map false
        val startedAt = prefs[Keys.WIDGET_LOADING_STARTED_AT] ?: return@map false
        val elapsed = System.currentTimeMillis() - startedAt
        elapsed in 0L..WIDGET_LOADING_TTL_MILLIS
    }

    suspend fun getPreferencesOnce(): UserPreferences {
        purgeLegacyPlaintextKeyIfPresent()
        return preferencesFlow.first()
    }

    private suspend fun purgeLegacyPlaintextKeyIfPresent() {
        if (legacyKeyPurged) return
        cleanupMutex.withLock {
            if (legacyKeyPurged) return
            val current = dataStore.data.first()
            if (current.contains(Keys.LEGACY_EL_TOQUE_API_KEY)) {
                dataStore.edit { it.remove(Keys.LEGACY_EL_TOQUE_API_KEY) }
            }
            legacyKeyPurged = true
        }
    }

    suspend fun setPrimaryCurrency(code: String) {
        val normalized = AlertCurrencies.normalizeCode(code)
        if (normalized.isBlank()) return
        dataStore.edit { it[Keys.PRIMARY_CURRENCY] = normalized }
    }

    suspend fun setSyncIntervalMinutes(minutes: Int) {
        dataStore.edit { it[Keys.SYNC_INTERVAL_MINUTES] = minutes }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.id }
    }

    suspend fun setAccentPalette(palette: AppAccentPalette) {
        dataStore.edit { it[Keys.ACCENT_PALETTE] = palette.id }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        dataStore.edit { it[Keys.USE_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setSnowfallEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SNOWFALL_ENABLED] = enabled }
    }

    suspend fun setIncludeBccOfficial(enabled: Boolean) {
        dataStore.edit { it[Keys.INCLUDE_BCC_OFFICIAL] = enabled }
    }

    suspend fun setRateAlertsEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.RATE_ALERTS_ENABLED] = enabled
            if (!enabled) {
                prefs[Keys.ALERT_TRIGGERED_CODES] = emptySet()
            }
        }
    }

    suspend fun setSecondaryAlertCurrency(code: String) {
        val normalized = AlertCurrencies.normalizeCode(code)
        if (normalized.isBlank()) return
        dataStore.edit { prefs ->
            prefs[Keys.SECONDARY_ALERT_CURRENCY] = normalized
            val currentMonitored = prefs[Keys.ALERT_MONITORED_CODES] ?: emptySet()
            prefs[Keys.ALERT_MONITORED_CODES] = currentMonitored + normalized
        }
    }

    suspend fun updateRateAlertRule(code: String, enabled: Boolean, thresholdCup: Double?) {
        val normalized = AlertCurrencies.normalizeCode(code)
        if (normalized.isBlank()) return
        dataStore.edit { prefs ->
            val currentMonitored = prefs[Keys.ALERT_MONITORED_CODES] ?: emptySet()
            prefs[Keys.ALERT_MONITORED_CODES] = currentMonitored + normalized
            prefs[Keys.alertEnabledKey(normalized)] = enabled
            if (thresholdCup != null && thresholdCup.isFinite() && thresholdCup > 0.0) {
                prefs[Keys.alertThresholdKey(normalized)] = thresholdCup
            } else {
                prefs.remove(Keys.alertThresholdKey(normalized))
            }
            val currentTriggered = prefs[Keys.ALERT_TRIGGERED_CODES] ?: emptySet()
            prefs[Keys.ALERT_TRIGGERED_CODES] = currentTriggered - normalized
        }
    }

    suspend fun updateRateAlertConfig(
        code: String,
        targetEnabled: Boolean,
        thresholdCup: Double?,
        inclusiveThreshold: Boolean,
        riseEnabled: Boolean,
        riseAmountCup: Double?,
        baselineCup: Double?
    ) {
        val normalized = AlertCurrencies.normalizeCode(code)
        if (normalized.isBlank()) return
        dataStore.edit { prefs ->
            val currentMonitored = prefs[Keys.ALERT_MONITORED_CODES] ?: emptySet()
            prefs[Keys.ALERT_MONITORED_CODES] = currentMonitored + normalized

            prefs[Keys.alertEnabledKey(normalized)] = targetEnabled
            prefs[Keys.alertInclusiveKey(normalized)] = inclusiveThreshold
            if (thresholdCup != null && thresholdCup.isFinite() && thresholdCup > 0.0) {
                prefs[Keys.alertThresholdKey(normalized)] = thresholdCup
            } else {
                prefs.remove(Keys.alertThresholdKey(normalized))
            }

            prefs[Keys.alertRiseEnabledKey(normalized)] = riseEnabled
            if (riseAmountCup != null && riseAmountCup.isFinite() && riseAmountCup > 0.0) {
                prefs[Keys.alertRiseAmountKey(normalized)] = riseAmountCup
            } else {
                prefs.remove(Keys.alertRiseAmountKey(normalized))
            }
            if (baselineCup != null && baselineCup.isFinite() && baselineCup > 0.0) {
                prefs[Keys.alertBaselineKey(normalized)] = baselineCup
            } else if (!riseEnabled) {
                prefs.remove(Keys.alertBaselineKey(normalized))
            }

            val currentTriggered = prefs[Keys.ALERT_TRIGGERED_CODES] ?: emptySet()
            prefs[Keys.ALERT_TRIGGERED_CODES] =
                currentTriggered - normalized - AlertCurrencies.riseTriggerToken(normalized)
        }
    }

    suspend fun updateRiseBaselinesIfMissing(baselines: Map<String, Double>) {
        if (baselines.isEmpty()) return
        dataStore.edit { prefs ->
            baselines.forEach { (rawCode, value) ->
                if (!value.isFinite() || value <= 0.0) return@forEach
                val normalized = AlertCurrencies.normalizeCode(rawCode)
                val existing = prefs[Keys.alertBaselineKey(normalized)]
                if (existing == null || !existing.isFinite() || existing <= 0.0) {
                    prefs[Keys.alertBaselineKey(normalized)] = value
                }
            }
        }
    }

    suspend fun setTriggeredAlertCurrencies(codes: Set<String>) {
        dataStore.edit { prefs ->
            prefs[Keys.ALERT_TRIGGERED_CODES] = codes
        }
    }

    suspend fun updateWorkerMetadata(
        status: ApiDataStatus,
        stale: Boolean,
        lastError: String?,
        lastSuccessfulFetchMillis: Long?,
        refreshIntervalSeconds: Int?,
        attemptMillis: Long,
        historySyncMillis: Long? = null,
        availableHistoryDays: Int? = null,
        requestedHistoryDays: Int? = null
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.WORKER_STATUS] = status.wireValue
            prefs[Keys.WORKER_STALE] = stale
            if (!lastError.isNullOrBlank()) {
                prefs[Keys.WORKER_LAST_ERROR] = lastError
            } else {
                prefs.remove(Keys.WORKER_LAST_ERROR)
            }
            if (lastSuccessfulFetchMillis != null) {
                prefs[Keys.WORKER_LAST_SUCCESSFUL_FETCH] = lastSuccessfulFetchMillis
            }
            if (refreshIntervalSeconds != null && refreshIntervalSeconds >= 60) {
                prefs[Keys.WORKER_REFRESH_INTERVAL_SECONDS] = refreshIntervalSeconds
            }
            if (historySyncMillis != null) {
                prefs[Keys.WORKER_LAST_HISTORY_SYNC] = historySyncMillis
            }
            if (availableHistoryDays != null) {
                prefs[Keys.WORKER_AVAILABLE_HISTORY_DAYS] = availableHistoryDays
            }
            if (requestedHistoryDays != null) {
                prefs[Keys.WORKER_REQUESTED_HISTORY_DAYS] = requestedHistoryDays
            }
            prefs[Keys.LAST_WEB_SYNC_ATTEMPT] = attemptMillis
        }
    }

    suspend fun updateWorkerHistoryMetadata(
        historySyncMillis: Long,
        requestedDays: Int,
        availableDays: Int?
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.WORKER_LAST_HISTORY_SYNC] = historySyncMillis
            prefs[Keys.WORKER_REQUESTED_HISTORY_DAYS] = requestedDays
            if (availableDays != null) {
                prefs[Keys.WORKER_AVAILABLE_HISTORY_DAYS] = availableDays
            }
        }
    }

    suspend fun updateCubaDivisasCacheHeaders(etag: String?, lastModified: String?, attemptMillis: Long) {
        dataStore.edit { prefs ->
            if (!etag.isNullOrBlank()) {
                prefs[Keys.CUBADIVISAS_ETAG] = etag
            } else {
                prefs.remove(Keys.CUBADIVISAS_ETAG)
            }
            if (!lastModified.isNullOrBlank()) {
                prefs[Keys.CUBADIVISAS_LAST_MODIFIED] = lastModified
            } else {
                prefs.remove(Keys.CUBADIVISAS_LAST_MODIFIED)
            }
            prefs[Keys.LAST_WEB_SYNC_ATTEMPT] = attemptMillis
        }
    }

    suspend fun clearCubaDivisasCacheHeaders() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.CUBADIVISAS_ETAG)
            prefs.remove(Keys.CUBADIVISAS_LAST_MODIFIED)
        }
    }

    suspend fun updateBccCacheHeaders(etag: String?, lastModified: String?, attemptMillis: Long) {
        dataStore.edit { prefs ->
            if (!etag.isNullOrBlank()) {
                prefs[Keys.BCC_ETAG] = etag
            } else {
                prefs.remove(Keys.BCC_ETAG)
            }
            if (!lastModified.isNullOrBlank()) {
                prefs[Keys.BCC_LAST_MODIFIED] = lastModified
            } else {
                prefs.remove(Keys.BCC_LAST_MODIFIED)
            }
            prefs[Keys.LAST_WEB_SYNC_ATTEMPT] = attemptMillis
        }
    }

    suspend fun clearBccCacheHeaders() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.BCC_ETAG)
            prefs.remove(Keys.BCC_LAST_MODIFIED)
        }
    }

    suspend fun recordSyncAttempt(attemptMillis: Long) {
        dataStore.edit { prefs ->
            prefs[Keys.LAST_WEB_SYNC_ATTEMPT] = attemptMillis
        }
    }

    suspend fun setWidgetLoading(loading: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.WIDGET_LOADING] = loading
            if (loading) {
                prefs[Keys.WIDGET_LOADING_STARTED_AT] = System.currentTimeMillis()
            } else {
                prefs.remove(Keys.WIDGET_LOADING_STARTED_AT)
            }
        }
    }

    companion object {
        internal const val WIDGET_LOADING_TTL_MILLIS = 90_000L
    }
}
