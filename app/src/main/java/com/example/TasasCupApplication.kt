package com.example

import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.example.data.local.prefs.UserPreferencesStore
import com.example.util.AppIconSwitcher
import com.example.widget.TasasWidgetReceiver
import com.example.worker.SyncScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class TasasCupApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var syncScheduler: SyncScheduler

    @Inject
    lateinit var preferencesStore: UserPreferencesStore

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var startedActivityCount = 0

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        registerBackgroundIconSync()
        com.example.worker.AppUpdateWorker.schedule(this)
        appScope.launch {
            val prefs = preferencesStore.getPreferencesOnce()
            syncScheduler.schedulePeriodicSync(prefs.syncIntervalMinutes)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                runCatching {
                    GlanceAppWidgetManager(this@TasasCupApplication)
                        .setWidgetPreviews(TasasWidgetReceiver::class)
                }
            }
        }
    }

    private fun registerBackgroundIconSync() {
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) {
                startedActivityCount++
            }
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) {
                startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
                if (startedActivityCount == 0 && !activity.isChangingConfigurations) {
                    appScope.launch(Dispatchers.IO) {
                        AppIconSwitcher.applyPendingIconSync(this@TasasCupApplication)
                    }
                }
            }
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
