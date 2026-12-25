package com.example.notifications

import android.Manifest
import android.app.Notification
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
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.util.HavanaTime
import java.time.Instant
import java.time.MonthDay
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

internal enum class SpecialHoliday(
    val date: MonthDay,
    val startHour: Int,
    val endHour: Int,
    val endMinute: Int = 59,
    val title: Int,
    val body: Int
) {
    NEW_YEAR(MonthDay.of(1, 1), 9, 13, 59, R.string.holiday_new_year, R.string.holiday_new_year_body),
    LOVE(MonthDay.of(2, 14), 9, 13, 59, R.string.holiday_love, R.string.holiday_love_body),
    WOMEN(MonthDay.of(3, 8), 8, 12, 59, R.string.holiday_women, R.string.holiday_women_body),
    EARTH(MonthDay.of(4, 22), 9, 13, 59, R.string.holiday_earth, R.string.holiday_earth_body),
    WORKERS(MonthDay.of(5, 1), 8, 12, 59, R.string.holiday_workers, R.string.holiday_workers_body),
    PEACE(MonthDay.of(9, 21), 9, 13, 59, R.string.holiday_peace, R.string.holiday_peace_body),
    CHRISTMAS_EVE(MonthDay.of(12, 24), 17, 22, 59, R.string.holiday_eve, R.string.holiday_eve_body),
    CHRISTMAS(MonthDay.of(12, 25), 9, 13, 59, R.string.holiday_christmas, R.string.holiday_christmas_body),
    INNOCENTS(MonthDay.of(12, 28), 10, 15, 59, R.string.holiday_innocents, R.string.holiday_innocents_body),
    YEAR_END(MonthDay.of(12, 31), 18, 23, 29, R.string.holiday_end, R.string.holiday_end_body);

    fun isWithinWindow(local: ZonedDateTime): Boolean {
        if (MonthDay.from(local) != date) return false
        val minuteOfDay = local.hour * 60 + local.minute
        return minuteOfDay in (startHour * 60)..(endHour * 60 + endMinute)
    }

    fun windowLabel(): String =
        "%02d/%02d · %02d:00–%02d:%02d".format(
            date.dayOfMonth,
            date.monthValue,
            startHour,
            endHour,
            endMinute
        )

    companion object {
        fun at(instant: Instant): SpecialHoliday? {
            val local = instant.atZone(HavanaTime.displayZoneFor(instant))
            return entries.firstOrNull { it.isWithinWindow(local) }
        }
    }
}

class SpecialHolidayWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val context = applicationContext
        val system = ensureChannel(context) ?: return@withContext Result.success()
        val now = Instant.now()
        val holiday = SpecialHoliday.at(now) ?: return@withContext Result.success()
        if (!canPost(context, system)) return@withContext Result.success()
        val year = HavanaTime.localDateFor(now).year
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = holiday.name
        if (prefs.getInt(key, Int.MIN_VALUE) >= year) return@withContext Result.success()
        val notification = buildNotification(context, holiday, NOTIFICATION_ID_ANNUAL)
        try {
            // Reserve before posting: prefer missing a greeting to repeating it after a crash.
            if (!prefs.edit().putInt(key, year).commit()) return@withContext Result.success()
            NotificationManagerCompat.from(context)
                .notify("special_holiday_${key}_$year", NOTIFICATION_ID_ANNUAL, notification)
        } catch (_: SecurityException) {
            // Permission may have been revoked between the check and posting.
        }
        Result.success()
    }

    companion object {
        private const val CHANNEL = "elcambio_special_holidays"
        private const val WORK_NAME = "elcambio_special_holidays"
        internal const val PREFS_NAME = "special_holiday_delivery"
        private const val NOTIFICATION_ID_ANNUAL = 7301
        private const val NOTIFICATION_ID_TEST_BASE = 7400

        private fun ensureChannel(context: Context): NotificationManager? {
            val system = context.getSystemService(NotificationManager::class.java) ?: return null
            system.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    context.getString(R.string.holiday_channel),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
            return system
        }

        private fun canPost(context: Context, system: NotificationManager): Boolean {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
            return NotificationManagerCompat.from(context).areNotificationsEnabled() &&
                system.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
        }

        private fun buildNotification(
            context: Context,
            holiday: SpecialHoliday,
            requestCode: Int
        ): Notification {
            val intent = PendingIntent.getActivity(
                context,
                requestCode,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val body = context.getString(holiday.body)
            return NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_tasascup)
                .setContentTitle(context.getString(holiday.title))
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setCategory(NotificationCompat.CATEGORY_SOCIAL)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .setContentIntent(intent)
                .build()
        }

        /** Lanza una prueba local sin registrar la entrega anual real. */
        internal fun sendTestNotification(context: Context, holiday: SpecialHoliday): Boolean {
            val system = ensureChannel(context) ?: return false
            if (!canPost(context, system)) return false
            val notificationId = NOTIFICATION_ID_TEST_BASE + holiday.ordinal
            val notification = buildNotification(context, holiday, notificationId)
            return try {
                NotificationManagerCompat.from(context)
                    .notify("special_holiday_test_${holiday.name}", notificationId, notification)
                true
            } catch (_: SecurityException) {
                false
            }
        }

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<SpecialHolidayWorker>(1, TimeUnit.HOURS).build()
            )
        }
    }
}
