package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.domain.model.AlertCurrencies
import com.example.domain.model.RateAlertType
import com.example.domain.model.RateEntry
import com.example.domain.model.UserPreferences
import com.example.util.Formatters
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class TriggeredRateAlert(
    val code: String,
    val displayName: String,
    val currentCup: Double,
    val thresholdCup: Double,
    val alertType: RateAlertType = RateAlertType.REACHES_TARGET,
    val riseAmountCup: Double? = null,
    val baselineCup: Double? = null
) {
    fun triggerToken(): String {
        val normalized = AlertCurrencies.normalizeCode(code)
        return when (alertType) {
            RateAlertType.REACHES_TARGET -> normalized
            RateAlertType.RISES_BY_AMOUNT -> AlertCurrencies.riseTriggerToken(normalized)
        }
    }
}

data class AlertDeliveryResult(
    /** Tokens accepted for posting by the OS; not proof that the user viewed them. */
    val deliveredTokens: Set<String>,
    val failedTokens: Set<String> = emptySet(),
    val permissionDenied: Boolean = false,
    val channelBlocked: Boolean = false
)

data class AlertEvaluationResult(
    val alertsToFire: List<TriggeredRateAlert>,
    val updatedTriggeredCodes: Set<String>,
    val baselinesToSeed: Map<String, Double> = emptyMap()
)

/**
 * Evalúa umbrales objetivo ("cuando llegue a X CUP") e incrementos respecto a base
 * ("cuando suba +X CUP") configurados por el usuario para la moneda actual o cualquier
 * divisa adicional. Se rearma automáticamente al volver por debajo o editar la regla.
 */
object RateAlertEvaluator {
    fun evaluate(
        rates: List<RateEntry>,
        prefs: UserPreferences
    ): AlertEvaluationResult {
        if (!prefs.rateAlertsEnabled || rates.isEmpty()) {
            return AlertEvaluationResult(
                alertsToFire = emptyList(),
                updatedTriggeredCodes = if (!prefs.rateAlertsEnabled) emptySet() else prefs.triggeredAlertCurrencies
            )
        }

        val ratesByNormalizedCode = rates.associateBy { AlertCurrencies.normalizeCode(it.code) }
        val alertsToFire = mutableListOf<TriggeredRateAlert>()
        val updatedTriggered = prefs.triggeredAlertCurrencies.toMutableSet()
        val baselinesToSeed = mutableMapOf<String, Double>()

        val candidateCodes = (
            AlertCurrencies.SUPPORTED +
                prefs.rateAlertRules.keys.map(AlertCurrencies::normalizeCode) +
                listOf(
                    AlertCurrencies.normalizeCode(prefs.primaryCurrency),
                    AlertCurrencies.normalizeCode(prefs.secondaryAlertCurrency)
                )
            ).distinct()

        candidateCodes.forEach { code ->
            val rule = prefs.rateAlertRules[code]
            val riseToken = AlertCurrencies.riseTriggerToken(code)
            if (rule == null) {
                updatedTriggered.remove(code)
                updatedTriggered.remove(riseToken)
                return@forEach
            }

            val rate = ratesByNormalizedCode[code]
            val validRate = rate != null && rate.cup.isFinite() && rate.cup > 0.0

            // 1. Regla "cuando llegue a X CUP"
            val threshold = rule.thresholdCup
            if (!rule.enabled || threshold == null || !threshold.isFinite() || threshold <= 0.0) {
                updatedTriggered.remove(code)
            } else if (validRate) {
                val reached = if (rule.inclusiveThreshold) {
                    rate.cup >= threshold
                } else {
                    rate.cup > threshold
                }
                if (reached) {
                    if (code !in updatedTriggered) {
                        alertsToFire += TriggeredRateAlert(
                            code = code,
                            displayName = Formatters.currencyShortCode(code),
                            currentCup = rate.cup,
                            thresholdCup = threshold,
                            alertType = RateAlertType.REACHES_TARGET
                        )
                    }
                    updatedTriggered.add(code)
                } else {
                    updatedTriggered.remove(code)
                }
            }

            // 2. Regla "cuando suba +X CUP" desde la base registrada
            val riseAmount = rule.riseAmountCup
            if (!rule.riseEnabled || riseAmount == null || !riseAmount.isFinite() || riseAmount <= 0.0) {
                updatedTriggered.remove(riseToken)
            } else if (validRate) {
                val baseline = rule.baselineCup?.takeIf { it.isFinite() && it > 0.0 }
                if (baseline == null) {
                    baselinesToSeed[code] = rate.cup
                    updatedTriggered.remove(riseToken)
                } else {
                    val riseTarget = baseline + riseAmount
                    if (rate.cup >= riseTarget) {
                        if (riseToken !in updatedTriggered) {
                            alertsToFire += TriggeredRateAlert(
                                code = code,
                                displayName = Formatters.currencyShortCode(code),
                                currentCup = rate.cup,
                                thresholdCup = riseTarget,
                                alertType = RateAlertType.RISES_BY_AMOUNT,
                                riseAmountCup = riseAmount,
                                baselineCup = baseline
                            )
                        }
                        updatedTriggered.add(riseToken)
                    } else {
                        updatedTriggered.remove(riseToken)
                    }
                }
            }
        }

        return AlertEvaluationResult(
            alertsToFire = alertsToFire,
            updatedTriggeredCodes = updatedTriggered,
            baselinesToSeed = baselinesToSeed
        )
    }
}

interface RateAlertNotifier {
    fun notifyAlerts(alerts: List<TriggeredRateAlert>)

    fun notifyAlertsWithResult(alerts: List<TriggeredRateAlert>): AlertDeliveryResult {
        if (alerts.isEmpty()) return AlertDeliveryResult(emptySet())
        notifyAlerts(alerts)
        return AlertDeliveryResult(
            deliveredTokens = alerts.mapTo(mutableSetOf()) { it.triggerToken() }
        )
    }
}

object NoOpRateAlertNotifier : RateAlertNotifier {
    override fun notifyAlerts(alerts: List<TriggeredRateAlert>) = Unit
    override fun notifyAlertsWithResult(alerts: List<TriggeredRateAlert>): AlertDeliveryResult =
        AlertDeliveryResult(
            deliveredTokens = emptySet(),
            failedTokens = alerts.mapTo(mutableSetOf()) { it.triggerToken() }
        )
}

@Singleton
class AndroidRateAlertNotifier @Inject constructor(
    @ApplicationContext private val context: Context
) : RateAlertNotifier {

    override fun notifyAlerts(alerts: List<TriggeredRateAlert>) {
        notifyAlertsWithResult(alerts)
    }

    override fun notifyAlertsWithResult(alerts: List<TriggeredRateAlert>): AlertDeliveryResult {
        if (alerts.isEmpty()) return AlertDeliveryResult(emptySet())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                return AlertDeliveryResult(
                    deliveredTokens = emptySet(),
                    failedTokens = alerts.mapTo(mutableSetOf()) { it.triggerToken() },
                    permissionDenied = true
                )
            }
        }

        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) {
            return AlertDeliveryResult(
                deliveredTokens = emptySet(),
                failedTokens = alerts.mapTo(mutableSetOf()) { it.triggerToken() },
                permissionDenied = true
            )
        }

        val channelBlocked = ensureChannelAndCheckBlocked()
        if (channelBlocked) {
            return AlertDeliveryResult(
                deliveredTokens = emptySet(),
                failedTokens = alerts.mapTo(mutableSetOf()) { it.triggerToken() },
                permissionDenied = false,
                channelBlocked = true
            )
        }
        val deliveredTokens = mutableSetOf<String>()
        val failedTokens = mutableSetOf<String>()
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        alerts.forEach { alert ->
            val symbol = Formatters.currencySymbol(alert.code)
            val (title, body) = when (alert.alertType) {
                RateAlertType.REACHES_TARGET -> {
                    val t = context.getString(
                        R.string.alert_notification_title,
                        symbol,
                        alert.displayName,
                        Formatters.formatCup(alert.currentCup)
                    )
                    val b = context.getString(
                        R.string.alert_notification_body,
                        alert.displayName,
                        Formatters.formatCup(alert.thresholdCup),
                        Formatters.formatCup(alert.currentCup)
                    )
                    t to b
                }
                RateAlertType.RISES_BY_AMOUNT -> {
                    val riseText = Formatters.formatCup(alert.riseAmountCup ?: 0.0)
                    val baseText = Formatters.formatCup(alert.baselineCup ?: alert.currentCup)
                    val t = context.getString(
                        R.string.alert_notification_rise_title,
                        symbol,
                        alert.displayName,
                        riseText
                    )
                    val b = context.getString(
                        R.string.alert_notification_rise_body,
                        alert.displayName,
                        riseText,
                        baseText,
                        Formatters.formatCup(alert.currentCup)
                    )
                    t to b
                }
            }
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_tasascup)
                .setColor(0xFF006B76.toInt())
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            val codeBucket = abs(AlertCurrencies.normalizeCode(alert.code).hashCode()) % 400
            val notificationId = NOTIFICATION_ID_BASE + codeBucket * 2 + alert.alertType.ordinal
            val posted = runCatching {
                manager.notify(notificationId, notification)
            }.isSuccess
            if (posted) {
                deliveredTokens.add(alert.triggerToken())
            } else {
                failedTokens.add(alert.triggerToken())
            }
        }
        return AlertDeliveryResult(
            deliveredTokens = deliveredTokens,
            failedTokens = failedTokens,
            permissionDenied = false
        )
    }

    private fun ensureChannelAndCheckBlocked(): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return true
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        val channel = if (existing == null) {
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.alert_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.alert_channel_description)
                enableVibration(true)
            }.also { manager.createNotificationChannel(it) }
        } else {
            existing
        }
        val actual = manager.getNotificationChannel(CHANNEL_ID) ?: return true
        if (actual.importance == NotificationManager.IMPORTANCE_NONE) return true
        return android.os.Build.VERSION.SDK_INT >= 28 &&
            actual.group?.let { manager.getNotificationChannelGroup(it)?.isBlocked } == true
    }

    companion object {
        const val CHANNEL_ID = "tasascup_rate_alerts"
        private const val NOTIFICATION_ID_BASE = 4100
    }
}
