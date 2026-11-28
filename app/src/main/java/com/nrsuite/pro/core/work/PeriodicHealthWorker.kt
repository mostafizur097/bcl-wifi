package com.nrsuite.pro.core.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.data.repository.LogCategory
import com.nrsuite.pro.data.repository.LogLevel
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class PeriodicHealthWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val container = AppContainer.get(applicationContext)
            val settings = container.settingsDataStore.settingsFlow.first()
            container.loggingRepository.pruneOlderThanDays(settings.logRetentionDays)
            container.loggingRepository.log(
                category = LogCategory.RUNTIME,
                level = LogLevel.DEBUG,
                message = "Scheduled maintenance completed (retention: ${settings.logRetentionDays}d)"
            )
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "nrsuite_periodic_health_work"

        fun syncSchedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (enabled) {
                val request = PeriodicWorkRequestBuilder<PeriodicHealthWorker>(12, TimeUnit.HOURS)
                    .build()
                wm.enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            } else {
                wm.cancelUniqueWork(WORK_NAME)
            }
        }
    }
}
