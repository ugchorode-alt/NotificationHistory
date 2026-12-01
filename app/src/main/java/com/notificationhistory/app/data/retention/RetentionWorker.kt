package com.notificationhistory.app.data.retention

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.notificationhistory.app.NotificationHistoryApp
import java.util.concurrent.TimeUnit

class RetentionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as NotificationHistoryApp).container
        val policy = container.settingsRepository.settings.value.retentionPolicy
        val cutoff = policy.cutoffMillis() ?: return Result.success()
        return runCatching {
            container.repository.deleteUnpinnedOlderThan(cutoff)
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "notification_retention_cleanup"

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<RetentionWorker>(24, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun runImmediate(context: Context) {
            val request = OneTimeWorkRequestBuilder<RetentionWorker>().build()
            WorkManager.getInstance(context.applicationContext).enqueue(request)
        }
    }
}
