package com.example.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * Se ejecuta cuando Android reemplaza el paquete de la propia app tras instalar una actualización.
 * Limpia el APK obsoleto en caché, marca las novedades pendientes y publica una notificación
 * para abrir la app directamente en el registro de cambios de la nueva versión.
 */
class AppUpdatedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                handlePackageReplaced(
                    context = appContext,
                    installedVersionCode = BuildConfig.VERSION_CODE,
                    installedVersionName = BuildConfig.VERSION_NAME
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val KEY_PENDING_WHATS_NEW_BUILD = "pending_whats_new_build"
        const val KEY_PENDING_WHATS_NEW_VERSION = "pending_whats_new_version"
        const val KEY_SEEN_BUILD = "seen_build"
        private const val KEY_CACHED_VERSION_CODE = "cached_release_version_code"
        private const val APK_UPDATES_DIR = "apk_updates"

        internal fun handlePackageReplaced(
            context: Context,
            installedVersionCode: Int,
            installedVersionName: String,
            rescheduleWorker: Boolean = true
        ) {
            val prefs = context.getSharedPreferences(AppUpdateWorker.PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putInt(KEY_PENDING_WHATS_NEW_BUILD, installedVersionCode)
                .putString(KEY_PENDING_WHATS_NEW_VERSION, installedVersionName)
                .apply()

            val cachedCode = prefs.getLong(KEY_CACHED_VERSION_CODE, 0L)
            if (cachedCode in 1..installedVersionCode.toLong()) {
                clearObsoleteCachedApk(context, prefs)
            } else if (cachedCode == 0L) {
                clearObsoleteCachedApk(context, prefs)
            }

            if (rescheduleWorker) {
                runCatching { AppUpdateWorker.schedule(context) }
            }

            NotificationManagerCompat.from(context).cancel(AppUpdateWorker.NOTIFICATION_ID_AVAILABLE)
            postUpdatedNotificationIfPermitted(context, installedVersionName)
        }

        private fun clearObsoleteCachedApk(context: Context, prefs: android.content.SharedPreferences) {
            val updatesDir = File(context.cacheDir, APK_UPDATES_DIR)
            if (updatesDir.exists() && updatesDir.isDirectory) {
                updatesDir.listFiles().orEmpty().forEach { entry ->
                    if (entry.isFile) {
                        runCatching { entry.delete() }
                    }
                }
            }
            prefs.edit()
                .remove("cached_release_tag")
                .remove("cached_release_name")
                .remove("cached_release_body")
                .remove("cached_release_html_url")
                .remove("cached_release_published_at")
                .remove("cached_release_asset_name")
                .remove("cached_release_asset_url")
                .remove("cached_release_asset_size")
                .remove("cached_release_asset_sha256")
                .remove("cached_release_cert_sha256")
                .remove(KEY_CACHED_VERSION_CODE)
                .remove("cached_release_channel")
                .remove("cached_release_prerelease")
                .remove("cached_release_apk_path")
                .apply()
        }

        internal fun postUpdatedNotificationIfPermitted(context: Context, versionName: String) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(
                    AppUpdateWorker.CHANNEL,
                    context.getString(R.string.settings_section_updates),
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
            val notifications = NotificationManagerCompat.from(context)
            if (!notifications.areNotificationsEnabled() ||
                nm.getNotificationChannel(AppUpdateWorker.CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE
            ) {
                return
            }
            val openIntent = Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_SHOW_WHATS_NEW, true)
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                AppUpdateWorker.NOTIFICATION_ID_INSTALLED,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                notifications.notify(
                    AppUpdateWorker.NOTIFICATION_ID_INSTALLED,
                    NotificationCompat.Builder(context, AppUpdateWorker.CHANNEL)
                        .setSmallIcon(R.drawable.ic_stat_tasascup)
                        .setContentTitle(context.getString(R.string.updates_installed_notification_title, versionName))
                        .setContentText(context.getString(R.string.updates_installed_notification_body))
                        .setContentIntent(pendingIntent)
                        .setAutoCancel(true)
                        .build()
                )
            } catch (_: SecurityException) {
                // Permission revoked between check and notify.
            }
        }
    }
}
