package com.paisapulse.app

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.paisapulse.PaisaPulseApp
import com.paisapulse.notification.ListenerState
import com.paisapulse.utils.Permissions
import java.util.concurrent.TimeUnit

/**
 * Low-frequency background reconciliation (twice a day, battery-friendly):
 *  - asks Android to rebind the listener if access is granted but it is disconnected,
 *  - prunes processing fingerprints older than 30 days (they hold hashes only).
 */
class MaintenanceWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as PaisaPulseApp).container
        val settings = container.settingsRepository.current()
        if (settings.detectionEnabled && Permissions.isNotificationAccessGranted(applicationContext) && !ListenerState.connected.value) {
            Permissions.requestListenerRebind(applicationContext)
        }
        return runCatching {
            container.transactionRepository.pruneProcessedNotifications(System.currentTimeMillis() - RETENTION_MILLIS)
            Result.success()
        }.getOrElse { Result.retry() }
    }

    companion object {
        private const val NAME = "paisapulse-maintenance"
        private const val RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<MaintenanceWorker>(12, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
