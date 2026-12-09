package com.najimwifi.app.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

/** Scheduled portable backups require fresh owner opt-in after format migration. */
class BackupScheduler(context: Context) {
    companion object {
        private const val WORK = "najim_wifi_encrypted_drive_daily"
        internal const val ACCOUNT_KEY = "drive_account"
    }
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("najim_backup_job_status_v1", Context.MODE_PRIVATE)

    data class JobStatus(
        val enabled: Boolean, val result: String, val at: Long,
        val weekly: Boolean, val keep: Int, val allowCleanup: Boolean
    )

    fun status(): JobStatus = JobStatus(
        prefs.getBoolean("enabled", false) && prefs.getBoolean("portable_v1", false),
        if (prefs.getBoolean("enabled", false) && !prefs.getBoolean("portable_v1", false))
            "الجدولة القديمة متوقفة؛ أعد تفعيلها للموافقة على صيغة النسخ الجديدة"
        else if (prefs.getBoolean("enabled", false) && scheduledAccount() == null)
            "الجدولة السابقة بلا حساب محدد؛ أوقفها وأعد تفعيلها بعد ربط الحساب"
        else prefs.getString("result", "لم تُنفذ نسخة مجدولة بعد").orEmpty(),
        prefs.getLong("at", 0L),
        prefs.getBoolean("weekly", false),
        prefs.getInt("keep", 10).coerceIn(2, 20),
        // No implicit consent when migrating schedules from earlier builds.
        prefs.getBoolean("enabled", false) && prefs.getBoolean("portable_v1", false) &&
            scheduledAccount() != null && prefs.getBoolean("cleanup_approved", false)
    )

    fun recordStatus(result: String) {
        prefs.edit().putString("result", result.take(240))
            .putLong("at", System.currentTimeMillis()).apply()
    }

    fun configureHistory(keep: Int) {
        require(keep in listOf(3, 5, 10, 20))
        prefs.edit().putInt("keep", keep).apply()
    }

    fun scheduledAccount(): String? = prefs.getString(ACCOUNT_KEY, null)?.takeIf { it.isNotBlank() }

    fun enable(weekly: Boolean, keep: Int, allowCleanup: Boolean = false, accountName: String) {
        require(accountName.isNotBlank()) { "اختر حساب Google Drive أولًا" }
        require(!status().enabled || scheduledAccount() == accountName) {
            "أوقف الجدولة السابقة قبل تغيير حسابها"
        }
        configureHistory(keep)
        try {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED).build()
            val work = PeriodicWorkRequestBuilder<BackupWorker>(if (weekly) 7 else 1, TimeUnit.DAYS)
                .setConstraints(constraints)
                .setInputData(workDataOf(ACCOUNT_KEY to accountName))
                .build()
            // Persist the binding before enqueuing: a worker can start immediately.
            check(prefs.edit().putBoolean("enabled", true)
                .putBoolean("portable_v1", true)
                .putBoolean("weekly", weekly)
                .putBoolean("cleanup_approved", allowCleanup)
                .putString(ACCOUNT_KEY, accountName).commit()) { "تعذر حفظ حساب الجدولة" }
            WorkManager.getInstance(app).enqueueUniquePeriodicWork(
                WORK, ExistingPeriodicWorkPolicy.UPDATE, work
            )
            recordStatus(
                "النسخ ${if (weekly) "الأسبوعي" else "اليومي"} مفعّل؛ " +
                    if (allowCleanup) "الاحتفاظ بآخر $keep نسخ جديدة؛ النسخ السابقة محمية" 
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
        // Revoke the local binding first; even a worker awaiting cancellation must fail closed.
        check(prefs.edit().putBoolean("enabled", false)
            .putBoolean("cleanup_approved", false).remove(ACCOUNT_KEY).commit()) {
            "تعذر إيقاف الجدولة"
        }
        WorkManager.getInstance(app).cancelUniqueWork(WORK)
        recordStatus("النسخ المجدول متوقف؛ النسخ السابقة في Drive لم تُحذف")
    }

}
