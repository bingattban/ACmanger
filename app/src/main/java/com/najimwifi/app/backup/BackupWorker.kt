package com.najimwifi.app.backup

import android.content.Context
import android.net.Uri
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.najimwifi.app.data.di.AppContainer
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

/** Fresh consent grant each run; no OAuth access token in WorkManager Data. */
class BackupWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val scheduler = BackupScheduler(applicationContext)
        if (!scheduler.status().enabled) return Result.success()
        val accountName = inputData.getString(BackupScheduler.ACCOUNT_KEY)
        // Never let a legacy schedule or a switched account fall back to Google's default.
        if (accountName.isNullOrBlank() || scheduler.scheduledAccount() != accountName) {
            scheduler.recordStatus("أوقف الجدولة وأعد تفعيلها بعد اختيار حساب Google Drive")
            return Result.failure()
        }
        var archive: File? = null
        return try {
            val token = DriveAuthorization(applicationContext).tokenWithoutUi(accountName)
            val dir = File(applicationContext.cacheDir, "scheduled_backups")
                .apply { require(isDirectory || mkdirs()) }
            val buffer = File.createTempFile("pending_", ".njbak", dir)
            archive = buffer
            val manager = AppContainer.getInstance(applicationContext).localBackupManager
            manager.createBackup(Uri.fromFile(buffer))
            val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
                .withZone(ZoneOffset.UTC).format(Instant.now())
            val name = "Najim_${stamp}_${UUID.randomUUID().toString().take(8)}_portable.njbak"
            val client = DriveBackupClient(applicationContext)
            if (!scheduler.status().enabled || scheduler.scheduledAccount() != accountName) return Result.success()
            client.upload(token, buffer, name)
            // Read the latest owner consent *after* upload. Never delete by default.
            val policy = scheduler.status()
            val outcome = if (BackupRetentionPolicy.mayDeleteOldVersions(
                    policy.enabled && scheduler.scheduledAccount() == accountName, policy.allowCleanup
                )) {
                runCatching { client.prune(token, policy.keep) }.fold(
                    onSuccess = { "نُظّفت $it نسخة من الصيغة الجديدة فقط؛ النسخ السابقة محفوظة" },
                    onFailure = { "تعذر تنظيف النسخ الجديدة؛ الرفع نفسه ناجح" }
                )
            } else {
                "لم تُحذف أي نسخة قديمة"
            }
            scheduler.recordStatus("آخر رفع ناجح: $name؛ $outcome")
            Result.success()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            val issue = e.message ?: "تعذر النسخ المجدول"
            scheduler.recordStatus("آخر محاولة فشلت: $issue")
            if (issue.startsWith("AUTH_REQUIRED")) {
                Result.failure()
            } else if (runAttemptCount < 4 && e is IOException) {
                Result.retry()
            } else {
                Result.failure()
            }
        } finally {
            archive?.delete()
        }
    }
}
