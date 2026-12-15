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
import com.example.domain.model.AppAccentPalette
import com.example.domain.model.RateAlertRule
import com.example.domain.model.SyncSourcePreference
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tasascup_prefs")

@Singleton
class UserPreferencesStore(
    private val dataStore: DataStore<Preferences>,
    private val secureTokenStore: SecureTokenStore
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        secureTokenStore: SecureTokenStore
    ) : this(context.dataStore, secureTokenStore)

    private object Keys {
        val PRIMARY_CURRENCY = stringPreferencesKey("primary_currency")
        val SYNC_INTERVAL_MINUTES = intPreferencesKey("sync_interval_minutes")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val SYNC_SOURCE_PREF = stringPreferencesKey("sync_source_preference")
        val INCLUDE_BCC_OFFICIAL = booleanPreferencesKey("include_bcc_official")
        val LEGACY_EL_TOQUE_API_KEY = stringPreferencesKey("el_toque_api_key")
        val WEB_ETAG = stringPreferencesKey("web_etag")
        val WEB_LAST_MODIFIED = stringPreferencesKey("web_last_modified")
        val CUBADIVISAS_ETAG = stringPreferencesKey("cubadivisas_etag")
        val CUBADIVISAS_LAST_MODIFIED = stringPreferencesKey("cubadivisas_last_modified")
        val BCC_ETAG = stringPreferencesKey("bcc_etag")
        val BCC_LAST_MODIFIED = stringPreferencesKey("bcc_last_modified")
        val LAST_WEB_SYNC_ATTEMPT = longPreferencesKey("last_web_sync_attempt")
        val WIDGET_LOADING = booleanPreferencesKey("widget_loading")
        val RATE_ALERTS_ENABLED = booleanPreferencesKey("rate_alerts_enabled")
        val ALERT_TRIGGERED_CODES = stringSetPreferencesKey("alert_triggered_codes")

        fun alertEnabledKey(code: String) =
            booleanPreferencesKey("rate_alert_enabled_${code.lowercase()}")

        fun alertThresholdKey(code: String) =
            doublePreferencesKey("rate_alert_threshold_${code.lowercase()}")
    }

    private val migrationMutex = Mutex()
    private val hasApiKeyFlow = MutableStateFlow(secureTokenStore.hasToken())

    val preferencesFlow: Flow<UserPreferences> = combine(
        dataStore.data,
        hasApiKeyFlow
    ) { prefs, hasEncryptedKey ->
        val hasLegacyKey = !prefs[Keys.LEGACY_EL_TOQUE_API_KEY].isNullOrBlank()
        val alertRules = AlertCurrencies.SUPPORTED.associateWith { code ->
            RateAlertRule(
                code = code,
                enabled = prefs[Keys.alertEnabledKey(code)] ?: false,
                thresholdCup = prefs[Keys.alertThresholdKey(code)]?.takeIf { it.isFinite() && it > 0.0 }
            )
        }
        UserPreferences(
            primaryCurrency = prefs[Keys.PRIMARY_CURRENCY] ?: "USD",
            syncIntervalMinutes = prefs[Keys.SYNC_INTERVAL_MINUTES] ?: 30,
            themeMode = ThemeMode.fromId(prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.id),
            accentPalette = AppAccentPalette.fromId(
                prefs[Keys.ACCENT_PALETTE] ?: AppAccentPalette.CARIBE_TEAL.id
            ),
            useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: false,
            syncSourcePreference = SyncSourcePreference.fromId(
                prefs[Keys.SYNC_SOURCE_PREF] ?: SyncSourcePreference.AUTO_WEB_FIRST.id
            ),
            includeBccOfficial = prefs[Keys.INCLUDE_BCC_OFFICIAL] ?: true,
            hasApiKey = hasEncryptedKey || hasLegacyKey,
            webEtag = prefs[Keys.WEB_ETAG],
            webLastModified = prefs[Keys.WEB_LAST_MODIFIED],
            cubaDivisasEtag = prefs[Keys.CUBADIVISAS_ETAG],
            cubaDivisasLastModified = prefs[Keys.CUBADIVISAS_LAST_MODIFIED],
            bccEtag = prefs[Keys.BCC_ETAG],
            bccLastModified = prefs[Keys.BCC_LAST_MODIFIED],
            lastSyncAttemptEpochMillis = prefs[Keys.LAST_WEB_SYNC_ATTEMPT],
            rateAlertsEnabled = prefs[Keys.RATE_ALERTS_ENABLED] ?: false,
            rateAlertRules = alertRules,
            triggeredAlertCurrencies = prefs[Keys.ALERT_TRIGGERED_CODES] ?: emptySet()
        )
    }

    val isWidgetLoadingFlow: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[Keys.WIDGET_LOADING] ?: false
    }

    suspend fun getPreferencesOnce(): UserPreferences {
        migrateLegacyTokenIfNeeded()
        return preferencesFlow.first()
    }

    /**
     * Lee el token real exclusivamente en la capa de red (nunca se expone en modelos de UI).
     * Si existía una clave heredada en DataStore, la migra automáticamente al almacenamiento
     * cifrado con Android Keystore sin alterar las demás preferencias.
     */
    suspend fun getApiKeySecret(): String? {
        migrateLegacyTokenIfNeeded()
        return secureTokenStore.readToken()
    }

    suspend fun migrateLegacyTokenIfNeeded() = migrationMutex.withLock {
        val currentPrefs = dataStore.data.first()
        val legacyToken = currentPrefs[Keys.LEGACY_EL_TOQUE_API_KEY]?.trim()
        if (!legacyToken.isNullOrEmpty()) {
            secureTokenStore.saveToken(legacyToken)
            dataStore.edit { it.remove(Keys.LEGACY_EL_TOQUE_API_KEY) }
            hasApiKeyFlow.value = secureTokenStore.hasToken()
        }
    }

    suspend fun setPrimaryCurrency(code: String) {
        dataStore.edit { it[Keys.PRIMARY_CURRENCY] = code.uppercase() }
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

    suspend fun setSyncSourcePreference(pref: SyncSourcePreference) {
        dataStore.edit { it[Keys.SYNC_SOURCE_PREF] = pref.id }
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

    suspend fun updateRateAlertRule(code: String, enabled: Boolean, thresholdCup: Double?) {
        val normalized = AlertCurrencies.normalizeCode(code)
        if (normalized !in AlertCurrencies.SUPPORTED) return
        dataStore.edit { prefs ->
            prefs[Keys.alertEnabledKey(normalized)] = enabled
            if (thresholdCup != null && thresholdCup.isFinite() && thresholdCup > 0.0) {
                prefs[Keys.alertThresholdKey(normalized)] = thresholdCup
            } else {
                prefs.remove(Keys.alertThresholdKey(normalized))
            }
            // Rearmar alerta para esta moneda al modificar su regla o umbral
            val currentTriggered = prefs[Keys.ALERT_TRIGGERED_CODES] ?: emptySet()
            prefs[Keys.ALERT_TRIGGERED_CODES] = currentTriggered - normalized
        }
    }

    suspend fun setTriggeredAlertCurrencies(codes: Set<String>) {
        dataStore.edit { prefs ->
            prefs[Keys.ALERT_TRIGGERED_CODES] = codes
        }
    }

    suspend fun setElToqueApiKey(apiKey: String) = migrationMutex.withLock {
        val normalized = apiKey.trim()
        if (normalized.isEmpty()) {
            secureTokenStore.clearToken()
        } else {
            secureTokenStore.saveToken(normalized)
        }
        dataStore.edit { it.remove(Keys.LEGACY_EL_TOQUE_API_KEY) }
        hasApiKeyFlow.value = secureTokenStore.hasToken()
    }

    suspend fun clearElToqueApiKey() = migrationMutex.withLock {
        secureTokenStore.clearToken()
        dataStore.edit { it.remove(Keys.LEGACY_EL_TOQUE_API_KEY) }
        hasApiKeyFlow.value = false
    }

    suspend fun updateWebCacheHeaders(etag: String?, lastModified: String?, attemptMillis: Long) {
        dataStore.edit { prefs ->
            if (!etag.isNullOrBlank()) {
                prefs[Keys.WEB_ETAG] = etag
            } else {
                prefs.remove(Keys.WEB_ETAG)
            }
            if (!lastModified.isNullOrBlank()) {
                prefs[Keys.WEB_LAST_MODIFIED] = lastModified
            } else {
                prefs.remove(Keys.WEB_LAST_MODIFIED)
            }
            prefs[Keys.LAST_WEB_SYNC_ATTEMPT] = attemptMillis
        }
    }

    suspend fun clearWebCacheHeaders() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.WEB_ETAG)
            prefs.remove(Keys.WEB_LAST_MODIFIED)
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
        dataStore.edit { it[Keys.WIDGET_LOADING] = loading }
    }
}
