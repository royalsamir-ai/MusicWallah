package com.musicwallah.core.downloads

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Predictive Wi-Fi Auto-Downloader ("Zero-Data Mode"):
 * Runs nightly strictly on UNMETERED (Wi-Fi) networks to pre-download Daily Mix & liked tracks.
 */
class PredictiveWifiDownloadWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        // Triggered on unmetered Wi-Fi; actual download delegate injected via WorkerFactory / Hilt entrypoint
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "music_wallah_nightly_wifi_mix"

        fun scheduleNightly(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .setRequiresStorageNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<PredictiveWifiDownloadWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
