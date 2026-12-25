package com.example.worker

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
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.example.MainActivity
import com.example.R
import com.example.data.repository.AppUpdateManager
import com.example.domain.model.AppUpdateState
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Instant
import com.example.util.HavanaTime
import java.util.concurrent.TimeUnit

@HiltWorker
class AppUpdateWorker @AssistedInject constructor(
    @Assisted context: Context, @Assisted params: WorkerParameters,
    private val manager: AppUpdateManager
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!manager.automatic.value) return Result.success()
        val source = inputData.getString(KEY_SOURCE) ?: SOURCE_PERIODIC
        if (source == SOURCE_PERIODIC && !isWithinDaytimeWindow(Instant.now().let { it.atZone(HavanaTime.displayZoneFor(it)).hour })) {
            return Result.success()
        }
        manager.checkForUpdates()
        val release = when (val state = manager.state.value) {
            is AppUpdateState.UpdateAvailable -> state.release
            is AppUpdateState.ReadyToInstall -> state.release
            is AppUpdateState.Error -> return if (state.errorKind == com.example.domain.model.AppUpdateErrorKind.NETWORK && runAttemptCount < 2) Result.retry() else Result.success()
            else -> return Result.success()
        }
        val ctx = applicationContext
        if (!manager.automatic.value || (release.isPrerelease && manager.channel.value != com.example.domain.model.UpdateChannel.BETA)) return Result.success()
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return Result.success()
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return Result.success()
        nm.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.settings_section_updates), NotificationManager.IMPORTANCE_DEFAULT))
        val notifications = NotificationManagerCompat.from(ctx)
        if (!notifications.areNotificationsEnabled() || nm.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return Result.success()
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = "notified_" + manager.channel.value.wireValue
        val code = release.versionCode ?: return Result.success()
        if (code <= com.example.BuildConfig.VERSION_CODE.toLong()) return Result.success()
        val intent = Intent(ctx, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_SHOW_UPDATE_MODAL, true)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(ctx, NOTIFICATION_ID_AVAILABLE, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        synchronized(notificationLock) {
            if (prefs.getLong(key, 0) >= code) return Result.success()
            try {
                notifications.notify(NOTIFICATION_ID_AVAILABLE, NotificationCompat.Builder(ctx, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_tasascup)
                    .setContentTitle(ctx.getString(R.string.updates_notification_title))
                    .setContentText(release.name).setContentIntent(pending).setAutoCancel(true).build())
                prefs.edit().putLong(key, code).apply()
            } catch (_: SecurityException) { /* Permission revoked between check and delivery. */ }
        }
        return Result.success()
    }

    companion object {
        const val CHANNEL = "app_updates"
        const val PREFS_NAME = "app_update_preferences"
        const val KEY_SOURCE = "check_source"
        const val SOURCE_PERIODIC = "periodic"
        const val SOURCE_OPEN = "open"
        const val DAYTIME_START_HOUR = 8
        const val DAYTIME_END_HOUR_EXCLUSIVE = 23
        const val NOTIFICATION_ID_AVAILABLE = 905
        const val NOTIFICATION_ID_INSTALLED = 906

        private val notificationLock = Any()
        private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        internal fun isWithinDaytimeWindow(hourOfDay: Int): Boolean =
            hourOfDay in DAYTIME_START_HOUR until DAYTIME_END_HOUR_EXCLUSIVE

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<AppUpdateWorker>(1, TimeUnit.HOURS)
                .setInputData(workDataOf(KEY_SOURCE to SOURCE_PERIODIC))
                .setConstraints(network)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "app_update_periodic",
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun onOpen(context: Context) {
            val request = OneTimeWorkRequestBuilder<AppUpdateWorker>()
                .setInputData(workDataOf(KEY_SOURCE to SOURCE_OPEN))
                .setConstraints(network)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "app_update_open",
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}
