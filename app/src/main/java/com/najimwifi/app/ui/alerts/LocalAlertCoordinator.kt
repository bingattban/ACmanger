package com.najimwifi.app.ui.alerts

import android.app.NotificationManager
import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters

/** Compatibility shim: retire all obsolete financial alerts, including pending work. */
class LocalAlertCoordinator(context: Context) {
    companion object {
        private const val WORK_NAME = "najim_local_financial_alerts_daily_v1"
        private const val CHANNEL_ID = "najim_financial_alerts_v1"
        private const val NOTIFICATION_ID = 11202
    }

    private val app = context.applicationContext

    fun retire() {
        WorkManager.getInstance(app).cancelUniqueWork(WORK_NAME)
        clearNotification()
    }

    private fun clearNotification() {
        val manager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIFICATION_ID)
        manager.deleteNotificationChannel(CHANNEL_ID)
    }

    // Preserve the previous WorkManager class name so already queued jobs can
    // finish harmlessly after an update, even before the main screen opens.
    class LocalFinancialAlertWorker(
        context: Context,
        params: WorkerParameters
    ) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            LocalAlertCoordinator(applicationContext).clearNotification()
            return Result.success()
        }
    }
}
