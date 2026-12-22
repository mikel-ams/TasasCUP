package com.example.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import com.example.data.local.prefs.UserPreferencesStore
import com.example.data.repository.RatesRepository
import com.example.data.repository.SyncResult
import com.example.data.repository.WidgetUpdater
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

@HiltWorker
class SyncRatesWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val ratesRepository: RatesRepository,
    private val preferencesStore: UserPreferencesStore,
    private val widgetUpdater: WidgetUpdater
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = runSyncWork(
        ratesRepository = ratesRepository,
        preferencesStore = preferencesStore,
        widgetUpdater = widgetUpdater,
        forceRefresh = inputData.getBoolean(KEY_FORCE_REFRESH, false),
        runAttemptCount = runAttemptCount
    )

    companion object {
        const val MAX_RETRY_ATTEMPTS = 2
        const val KEY_FORCE_REFRESH = "force_refresh"
        const val UNIQUE_PERIODIC_WORK = "tasascup_periodic_sync"
        const val UNIQUE_IMMEDIATE_WORK = "tasascup_immediate_sync"

        internal suspend fun runSyncWork(
            ratesRepository: RatesRepository,
            preferencesStore: UserPreferencesStore,
            widgetUpdater: WidgetUpdater,
            forceRefresh: Boolean,
            runAttemptCount: Int
        ): ListenableWorker.Result {
            val wasWidgetLoading = runCatching {
                preferencesStore.isWidgetLoadingFlow.first()
            }.getOrDefault(false)
            var syncResult: SyncResult? = null
            return try {
                val result = ratesRepository.syncRates(forceRefresh = forceRefresh)
                syncResult = result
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
            } finally {
                withContext(NonCancellable) {
                    if (wasWidgetLoading) {
                        runCatching { preferencesStore.setWidgetLoading(false) }
                    }
                    val needsWidgetRefresh = wasWidgetLoading ||
                        syncResult == null ||
                        syncResult is SyncResult.Failure
                    if (needsWidgetRefresh) {
                        runCatching { widgetUpdater.updateAllWidgets() }
                    }
                }
            }
        }
    }
}
