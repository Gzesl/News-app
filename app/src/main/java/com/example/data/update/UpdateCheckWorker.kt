package com.example.data.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BuildConfig
import java.util.concurrent.TimeUnit

/** Periodically checks public GitHub Releases and notifies when a newer version exists. */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val updater = AppUpdater(applicationContext, BuildConfig.VERSION_NAME)
        val check = updater.checkForUpdate()
        return check.fold(
            onSuccess = { result ->
                if (result is UpdateCheckResult.UpdateAvailable) {
                    UpdateNotifications.notifyUpdateAvailable(applicationContext, result.release.versionName)
                }
                Result.success()
            },
            // Network hiccups: let WorkManager retry with backoff; other errors wait for next period.
            onFailure = { if (it is java.io.IOException && it !is UpdateException) Result.retry() else Result.success() }
        )
    }

    companion object {
        private const val UNIQUE_NAME = "nabdh_update_check"

        /** Every 12 hours on any network; KEEP leaves an existing schedule untouched. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(12, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setInitialDelay(1, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
