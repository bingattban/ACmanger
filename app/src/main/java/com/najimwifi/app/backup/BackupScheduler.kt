package com.najimwifi.app.backup

import android.content.Context
import android.util.AtomicFile
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.io.File
import java.util.concurrent.TimeUnit

/** Scheduled portable backups require fresh owner opt-in after format migration. */
class BackupScheduler(context: Context) {
    companion object {
        private const val WORK = "najim_wifi_encrypted_drive_daily"
        private const val FILE = "najim_scheduled_backup_phrase_v1.bin"
    }
    private val app = context.applicationContext
    private val record = AtomicFile(File(app.noBackupFilesDir, FILE))
    private val prefs = app.getSharedPreferences("najim_backup_job_status_v1", Context.MODE_PRIVATE)

    data class JobStatus(
        val enabled: Boolean, val result: String, val at: Long,
        val weekly: Boolean, val keep: Int, val allowCleanup: Boolean
    )

    fun status(): JobStatus = JobStatus(
        prefs.getBoolean("enabled", false) && prefs.getBoolean("portable_v1", false),
        if (prefs.getBoolean("enabled", false) && !prefs.getBoolean("portable_v1", false))
            "الجدولة القديمة متوقفة؛ أعد تفعيلها للموافقة على صيغة النسخ الجديدة"
        else prefs.getString("result", "لم تُنفذ نسخة مجدولة بعد").orEmpty(),
        prefs.getLong("at", 0L),
        prefs.getBoolean("weekly", false),
        prefs.getInt("keep", 10).coerceIn(2, 20),
        // No implicit consent when migrating schedules from earlier builds.
        prefs.getBoolean("portable_v1", false) && prefs.getBoolean("cleanup_approved", false)
    )

    fun recordStatus(result: String) {
        prefs.edit().putString("result", result.take(240))
            .putLong("at", System.currentTimeMillis()).apply()
    }

    fun configureHistory(keep: Int) {
        require(keep in listOf(3, 5, 10, 20))
        prefs.edit().putInt("keep", keep).apply()
    }

    fun enable(weekly: Boolean, keep: Int, allowCleanup: Boolean = false) {
        configureHistory(keep)
        record.delete()
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED).build()
            val work = PeriodicWorkRequestBuilder<BackupWorker>(if (weekly) 7 else 1, TimeUnit.DAYS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(app).enqueueUniquePeriodicWork(
                WORK, ExistingPeriodicWorkPolicy.UPDATE, work
            )
            prefs.edit().putBoolean("enabled", true)
                .putBoolean("portable_v1", true)
                .putBoolean("weekly", weekly)
                .putBoolean("cleanup_approved", allowCleanup).apply()
            recordStatus(
                "النسخ ${if (weekly) "الأسبوعي" else "اليومي"} مفعّل؛ " +
                    if (allowCleanup) "تم السماح بالاحتفاظ بآخر $keep نسخ" 
                    else "لن تُحذف أي نسخة قديمة تلقائيًا"
            )
        } catch (e: Exception) {
            disable()
            throw e
        }
    }

    /** Withdrawing consent stops future cleanup immediately, even for a running schedule. */
    fun revokeCleanupConsent() {
        prefs.edit().putBoolean("cleanup_approved", false).commit().also { saved ->
            check(saved) { "تعذر حفظ إلغاء الموافقة على حذف النسخ" }
        }
    }

    fun disable() {
        WorkManager.getInstance(app).cancelUniqueWork(WORK)
        record.delete()
        prefs.edit().putBoolean("enabled", false)
            .putBoolean("cleanup_approved", false).apply()
        recordStatus("النسخ المجدول متوقف؛ النسخ السابقة في Drive لم تُحذف")
    }

}
