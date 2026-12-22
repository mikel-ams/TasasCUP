package com.example.data.repository

import com.example.domain.model.ApiDataStatus
import com.example.domain.model.DataSourceType
import java.time.Instant

enum class FreshnessState {
    FRESH,
    APPROXIMATE,
    STALE,
    DEGRADED,
    CACHED,
    UNAVAILABLE
}

data class FreshnessEvaluation(
    val state: FreshnessState,
    val isStale: Boolean,
    val isFutureTimestamp: Boolean
)

/**
 * Política centralizada para evaluar frescura de tasas, timestamps futuros
 * y elegibilidad para disparar alertas de precio.
 */
object RatesFreshnessPolicy {
    const val MAX_FUTURE_SKEW_MILLIS: Long = 2L * 60L * 60L * 1_000L
    const val PRIMARY_STALE_AGE_MILLIS: Long = 6L * 60L * 60L * 1_000L
    const val APPROXIMATE_STALE_AGE_MILLIS: Long = 8L * 60L * 60L * 1_000L
    const val FALLBACK_STALE_AGE_MILLIS: Long = 12L * 60L * 60L * 1_000L
    const val ALERT_MAX_AGE_MILLIS: Long = 24L * 60L * 60L * 1_000L

    fun isFutureTimestamp(timestampMillis: Long, nowMillis: Long): Boolean =
        timestampMillis > nowMillis + MAX_FUTURE_SKEW_MILLIS

    fun evaluate(
        source: DataSourceType,
        publicationTimestampMillis: Long?,
        nowMillis: Long,
        apiStatus: ApiDataStatus,
        apiReportedStale: Boolean,
        isApproximate: Boolean
    ): FreshnessEvaluation {
        if (publicationTimestampMillis == null) {
            return FreshnessEvaluation(
                state = FreshnessState.UNAVAILABLE,
                isStale = true,
                isFutureTimestamp = false
            )
        }

        val future = isFutureTimestamp(publicationTimestampMillis, nowMillis)
        val ageMillis = (nowMillis - publicationTimestampMillis).coerceAtLeast(0L)
        val ageThreshold = when (source) {
            DataSourceType.CUBADIVISAS -> FALLBACK_STALE_AGE_MILLIS
            DataSourceType.CACHE -> PRIMARY_STALE_AGE_MILLIS
            else -> if (isApproximate) APPROXIMATE_STALE_AGE_MILLIS else PRIMARY_STALE_AGE_MILLIS
        }
        val expiredByAge = ageMillis > ageThreshold
        val stale = apiReportedStale || apiStatus == ApiDataStatus.STALE || apiStatus == ApiDataStatus.UNAVAILABLE || expiredByAge || future

        val state = when {
            apiStatus == ApiDataStatus.UNAVAILABLE -> FreshnessState.UNAVAILABLE
            source == DataSourceType.CUBADIVISAS -> if (stale) FreshnessState.STALE else FreshnessState.DEGRADED
            apiStatus == ApiDataStatus.DEGRADED -> if (stale) FreshnessState.STALE else FreshnessState.DEGRADED
            stale -> FreshnessState.STALE
            source == DataSourceType.CACHE -> FreshnessState.CACHED
            isApproximate -> FreshnessState.APPROXIMATE
            else -> FreshnessState.FRESH
        }

        return FreshnessEvaluation(
            state = state,
            isStale = stale,
            isFutureTimestamp = future
        )
    }

    fun isFreshForAlerts(
        publicationTimestampMillis: Long?,
        nowMillis: Long,
        isStale: Boolean
    ): Boolean {
        if (isStale || publicationTimestampMillis == null) return false
        if (isFutureTimestamp(publicationTimestampMillis, nowMillis)) return false
        val ageMillis = nowMillis - publicationTimestampMillis
        return ageMillis in 0L..ALERT_MAX_AGE_MILLIS
    }

    fun sanitizePublicationInstant(
        candidateMillis: Long,
        nowMillis: Long
    ): Pair<Instant, Boolean> {
        return if (isFutureTimestamp(candidateMillis, nowMillis)) {
            Instant.ofEpochMilli(nowMillis) to true
        } else {
            Instant.ofEpochMilli(candidateMillis) to false
        }
    }
}
