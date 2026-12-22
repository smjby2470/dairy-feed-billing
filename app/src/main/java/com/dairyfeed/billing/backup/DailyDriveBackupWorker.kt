package com.dairyfeed.billing.backup

import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit

class DailyDriveBackupWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val manager = DriveBackupManager(applicationContext)
        if (!manager.getStatusInfo().isGoogleLinked) return Result.success()
        return when (val auth = manager.authorizeDrive()) {
            is AuthCheckResult.Ready -> if (manager.backupNow(auth.accessToken).isSuccess) Result.success() else Result.retry()
            is AuthCheckResult.NeedsConsent -> { manager.recordFailure("Google Drive permission needed."); Result.failure() }
            is AuthCheckResult.Error -> { manager.recordFailure(auth.message); Result.retry() }
        }
    }

    companion object {
        private const val WORK_NAME = "daily_google_drive_backup"
        fun scheduleDaily(context: Context) {
            val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val request = PeriodicWorkRequestBuilder<DailyDriveBackupWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}