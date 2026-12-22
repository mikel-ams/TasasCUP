package com.example.domain.model

import java.time.ZonedDateTime

enum class DataSourceType(val id: String) {
    WEB("web"),
    CUBADIVISAS("cubadivisas"),
    TELEGRAM("telegram"),
    API("api"),
    BCC("bcc"),
    CACHE("cache");

    companion object {
        fun fromId(id: String): DataSourceType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: API
    }
}

enum class ApiDataStatus(val wireValue: String) {
    OK("ok"),
    DEGRADED("degraded"),
    STALE("stale"),
    UNAVAILABLE("unavailable"),
    UNKNOWN("unknown");

    companion object {
        fun fromWire(raw: String?): ApiDataStatus = when (raw?.trim()?.lowercase()) {
            "ok" -> OK
            "degraded" -> DEGRADED
            "stale" -> STALE
            "unavailable" -> UNAVAILABLE
            else -> UNKNOWN
        }
    }
}

enum class ThemeMode(val id: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromId(id: String): ThemeMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SYSTEM
    }
}

enum class AppAccentPalette(val id: String) {
    CARIBE_TEAL("caribe_teal"),
    VERDE_BILLETE("verde_billete"),
    JADE_DIVISA("jade_divisa"),
    AZUL_BOVEDA("azul_boveda"),
    EURO_CLASICO("euro_clasico");

    companion object {
        fun fromId(id: String): AppAccentPalette =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: CARIBE_TEAL
    }
}

data class RateEntry(
    val code: String,
    val name: String,
    val cup: Double,
    val delta24h: Double?,
    val timestamp: ZonedDateTime,
    val source: String,
    val historicalMinCup: Double? = null,
    val historicalMaxCup: Double? = null,
    val historicalRangeDays: Int = 30,
    val isApproximateTimestamp: Boolean = false,
    val tipo: String? = null,
    val calculo: String? = null
)

data class BankRate(
    val entity: String,
    val currency: String,
    val buy: Double,
    val buyDelta: Double?,
    val sell: Double,
    val sellDelta: Double?,
    val timestamp: ZonedDateTime,
    val isApproximateTimestamp: Boolean = false
)

data class OfficialHistoryPoint(
    val currency: String,
    val segment: String,
    val cup: Double,
    val timestampEpochMillis: Long,
    val source: String = DataSourceType.BCC.id
)

data class WebSnapshot(
    val informal: List<RateEntry>,
    val formal: List<BankRate>,
    val source: DataSourceType = DataSourceType.API,
    val informalTimestamp: ZonedDateTime = informal.firstOrNull()?.timestamp ?: ZonedDateTime.now(),
    val formalTimestamp: ZonedDateTime? = formal.firstOrNull()?.timestamp,
    val isInformalApproximate: Boolean = informal.firstOrNull()?.isApproximateTimestamp ?: false,
    val isFormalApproximate: Boolean = formal.firstOrNull()?.isApproximateTimestamp ?: false,
    val fetchedAt: ZonedDateTime = informalTimestamp,
    val historicalInformal: List<RateEntry> = emptyList(),
    val historicalOfficial: List<OfficialHistoryPoint> = emptyList()
)

data class RateHistoryPoint(
    val code: String,
    val cup: Double,
    val delta24h: Double?,
    val timestampEpochMillis: Long,
    val source: String
)

enum class RateAlertType {
    REACHES_TARGET,
    RISES_BY_AMOUNT
}

data class RateAlertRule(
    val code: String,
    val enabled: Boolean = false,
    val thresholdCup: Double? = null,
    val inclusiveThreshold: Boolean = false,
    val riseEnabled: Boolean = false,
    val riseAmountCup: Double? = null,
    val baselineCup: Double? = null
)

object AlertCurrencies {
    const val USD = "USD"
    const val EUR = "EUR"
    const val CLASICA = "CLA"
    const val MLC = "MLC"
    const val RISE_TRIGGER_SUFFIX = ":RISE"

    val SUPPORTED: List<String> = listOf(USD, EUR, CLASICA, MLC)

    fun normalizeCode(code: String): String = when (code.trim().uppercase()) {
        "CLA", "CLASICA", "CLÁSICA" -> CLASICA
        else -> code.trim().uppercase()
    }

    fun riseTriggerToken(code: String): String = "${normalizeCode(code)}$RISE_TRIGGER_SUFFIX"

    fun defaultRules(): Map<String, RateAlertRule> =
        SUPPORTED.associateWith { RateAlertRule(code = it, enabled = false, thresholdCup = null) }
}

data class UserPreferences(
    val primaryCurrency: String = "USD",
    val secondaryAlertCurrency: String = "EUR",
    val syncIntervalMinutes: Int = 30,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPalette: AppAccentPalette = AppAccentPalette.CARIBE_TEAL,
    val useDynamicColor: Boolean = false,
    val snowfallEnabled: Boolean = true,
    val includeBccOfficial: Boolean = true,
    val cubaDivisasEtag: String? = null,
    val cubaDivisasLastModified: String? = null,
    val bccEtag: String? = null,
    val bccLastModified: String? = null,
    val lastSyncAttemptEpochMillis: Long? = null,
    val rateAlertsEnabled: Boolean = false,
    val rateAlertRules: Map<String, RateAlertRule> = AlertCurrencies.defaultRules(),
    val triggeredAlertCurrencies: Set<String> = emptySet(),
    val workerStatus: ApiDataStatus = ApiDataStatus.UNKNOWN,
    val workerStale: Boolean = false,
    val workerLastError: String? = null,
    val workerLastSuccessfulFetchMillis: Long? = null,
    val workerRefreshIntervalSeconds: Int = 1200,
    val workerLastHistorySyncMillis: Long? = null,
    val workerAvailableHistoryDays: Int? = null,
    val workerRequestedHistoryDays: Int? = null
)

sealed interface FetchOutcome {
    data class Success(
        val snapshot: WebSnapshot,
        val etag: String? = null,
        val lastModified: String? = null
    ) : FetchOutcome

    data object NotModified : FetchOutcome
}

interface RatesDataSource {
    val sourceType: DataSourceType
    suspend fun fetchLatest(forceRefresh: Boolean = false): FetchOutcome
}

class ParseException(message: String, cause: Throwable? = null) : Exception(message, cause)
