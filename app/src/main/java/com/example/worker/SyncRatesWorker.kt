package com.example.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.repository.RatesRepository
import com.example.data.repository.SyncResult
import com.example.data.repository.WidgetUpdater
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

@HiltWorker
class SyncRatesWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val ratesRepository: RatesRepository,
    private val preferencesStore: UserPreferencesStore,
    private val widgetUpdater: WidgetUpdater
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        // Independent delayed repaint survives process recreation; it never performs a network sync.
        if (inputData.getBoolean(KEY_WIDGET_REPAINT_ONLY, false)) {
            return try {
                widgetUpdater.updateAllWidgets()
                Result.success()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
            }
        }
        val widgetRefresh = inputData.getBoolean(KEY_WIDGET_REFRESH, false)
        return runSyncWork(
            ratesRepository = ratesRepository,
            preferencesStore = preferencesStore,
            widgetUpdater = widgetUpdater,
            forceRefresh = inputData.getBoolean(KEY_FORCE_REFRESH, false),
            runAttemptCount = runAttemptCount,
            widgetRefresh = widgetRefresh,
            scheduleWidgetRepaint = {
                val repaint = OneTimeWorkRequestBuilder<SyncRatesWorker>()
                    .setInitialDelay(UserPreferencesStore.WIDGET_LOADING_TTL_MILLIS + 1_000L, TimeUnit.MILLISECONDS)
                    .setInputData(workDataOf(KEY_WIDGET_REPAINT_ONLY to true))
                    .build()
                WorkManager.getInstance(applicationContext).enqueueUniqueWork(
                    UNIQUE_WIDGET_REPAINT, ExistingWorkPolicy.REPLACE, repaint
                )
            }
        )
    }

    companion object {
        const val MAX_RETRY_ATTEMPTS = 2
        const val KEY_FORCE_REFRESH = "force_refresh"
        const val KEY_WIDGET_REFRESH = "widget_refresh"
        private const val KEY_WIDGET_REPAINT_ONLY = "widget_repaint_only"
        private const val UNIQUE_WIDGET_REPAINT = "tasascup_widget_loading_repaint"
        const val UNIQUE_PERIODIC_WORK = "tasascup_periodic_sync"
        const val UNIQUE_IMMEDIATE_WORK = "tasascup_immediate_sync"

        internal suspend fun runSyncWork(
            ratesRepository: RatesRepository,
            preferencesStore: UserPreferencesStore,
            widgetUpdater: WidgetUpdater,
            forceRefresh: Boolean,
            runAttemptCount: Int,
            widgetRefresh: Boolean = false,
            scheduleWidgetRepaint: () -> Unit = {}
        ): ListenableWorker.Result {
            return try {
                if (widgetRefresh) {
                    preferencesStore.setWidgetLoading(true)
                    try {
                        scheduleWidgetRepaint()
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        // Final cleanup still repaints even if the delayed work could not be queued.
                    }
                    try {
                        widgetUpdater.updateAllWidgets()
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        // A rendering error must not prevent syncing.
                    }
                }
                val result = ratesRepository.syncRates(forceRefresh = forceRefresh)
                when (result) {
                    is SyncResult.Updated, is SyncResult.UpToDate -> ListenableWorker.Result.success()
                    is SyncResult.Failure -> {
                        if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                            ListenableWorker.Result.retry()
                        } else {
                            ListenableWorker.Result.failure()
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                if (runAttemptCount < MAX_RETRY_ATTEMPTS) ListenableWorker.Result.retry() else ListenableWorker.Result.failure()
            } finally {
                withContext(NonCancellable) {
                    if (widgetRefresh) {
                        runCatching { preferencesStore.setWidgetLoading(false) }
                    }
                    runCatching { widgetUpdater.updateAllWidgets() }
                }
            }
        }
    }
}
