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
import com.example.domain.model.RateEntry
import com.example.domain.model.UserPreferences
import com.example.util.Formatters
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class TriggeredRateAlert(
    val code: String,
    val displayName: String,
    val currentCup: Double,
    val thresholdCup: Double
)

data class AlertEvaluationResult(
    val alertsToFire: List<TriggeredRateAlert>,
    val updatedTriggeredCodes: Set<String>
)

/**
 * Evalúa umbrales personalizados definidos por el usuario para USD, EUR, Clásica y MLC.
 * Dispara alerta solo al cruzar por encima del umbral y se rearma automáticamente
 * cuando la tasa vuelve a estar en o por debajo del umbral o el usuario edita la regla.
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

        AlertCurrencies.SUPPORTED.forEach { code ->
            val rule = prefs.rateAlertRules[code]
            val threshold = rule?.thresholdCup
            if (rule == null || !rule.enabled || threshold == null || !threshold.isFinite() || threshold <= 0.0) {
                updatedTriggered.remove(code)
                return@forEach
            }

            val rate = ratesByNormalizedCode[code] ?: return@forEach
            if (!rate.cup.isFinite() || rate.cup <= 0.0) return@forEach

            if (rate.cup > threshold) {
                if (code !in updatedTriggered) {
                    alertsToFire += TriggeredRateAlert(
                        code = code,
                        displayName = Formatters.currencyShortCode(code),
                        currentCup = rate.cup,
                        thresholdCup = threshold
                    )
                }
                updatedTriggered.add(code)
            } else {
                // La cotización volvió a estar <= umbral: rearmar alerta para el próximo cruce
                updatedTriggered.remove(code)
            }
        }

        return AlertEvaluationResult(
            alertsToFire = alertsToFire,
            updatedTriggeredCodes = updatedTriggered
        )
    }
}

interface RateAlertNotifier {
    fun notifyAlerts(alerts: List<TriggeredRateAlert>)
}

object NoOpRateAlertNotifier : RateAlertNotifier {
    override fun notifyAlerts(alerts: List<TriggeredRateAlert>) = Unit
}

@Singleton
class AndroidRateAlertNotifier @Inject constructor(
    @ApplicationContext private val context: Context
) : RateAlertNotifier {

    override fun notifyAlerts(alerts: List<TriggeredRateAlert>) {
        if (alerts.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel()
        val manager = NotificationManagerCompat.from(context)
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
            val title = context.getString(
                R.string.alert_notification_title,
                symbol,
                alert.displayName,
                Formatters.formatCup(alert.currentCup)
            )
            val body = context.getString(
                R.string.alert_notification_body,
                alert.displayName,
                Formatters.formatCup(alert.thresholdCup),
                Formatters.formatCup(alert.currentCup)
            )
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

            val notificationId = NOTIFICATION_ID_BASE + AlertCurrencies.SUPPORTED.indexOf(alert.code).coerceAtLeast(0)
            runCatching {
                manager.notify(notificationId, notification)
            }
        }
    }

    private fun ensureChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.alert_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.alert_channel_description)
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "tasascup_rate_alerts"
        private const val NOTIFICATION_ID_BASE = 4100
    }
}
