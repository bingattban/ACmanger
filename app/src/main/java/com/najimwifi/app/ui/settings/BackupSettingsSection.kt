package com.najimwifi.app.ui.settings


import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import com.najimwifi.app.ui.theme.najimCardBorder
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore

import android.app.Activity
import android.accounts.AccountManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.najimwifi.app.backup.BackupPreview
import com.najimwifi.app.backup.BackupRetentionPolicy
import com.najimwifi.app.backup.BackupKind
import com.najimwifi.app.backup.LegacyBackupAccess
import com.najimwifi.app.backup.BackupScheduler
import com.najimwifi.app.backup.DriveAuthorization
import com.najimwifi.app.backup.DriveBackupClient
import com.najimwifi.app.backup.DriveBackupVersion
import com.najimwifi.app.backup.DriveSigningFingerprint
import com.najimwifi.app.BuildConfig
import com.najimwifi.app.diagnostics.NajimDiagnostics
import com.najimwifi.app.data.di.AppContainer
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun BackupSettingsSection(container: AppContainer, showTitle: Boolean = true) {
    val context = LocalContext.current.applicationContext
    val local = remember(container) { container.localBackupManager }
    val scheduler = remember(context) { BackupScheduler(context) }
    val drive = remember(context) { DriveBackupClient(context) }
    val installedSha1 = remember(context) {
        if (BuildConfig.DEBUG) DriveSigningFingerprint.installedAppSha1(context) else null
    }
    val authorization = remember(context) { DriveAuthorization(context) }
    val scope = rememberCoroutineScope()

    val sharedSession = LocalDriveConnectionSession.current
    val session = sharedSession ?: remember(context) { DriveConnectionSession(authorization.selectedAccount()) }
    var selectedAccount by session.selectedAccount
    var token by session.token
    var authIssue by session.authIssue
    var manualAuthorizing by session.manualAuthorizing
    val authorizing = manualAuthorizing || session.checking.value
    var issue by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var busy by session.manualTask
    var versions by remember { mutableStateOf<List<DriveBackupVersion>>(emptyList()) }
    var versionsRequested by remember { mutableStateOf(false) }
    var currentStatus by remember { mutableStateOf(scheduler.status()) }
    var scheduleExpanded by remember { mutableStateOf(currentStatus.enabled) }
    var weekly by remember { mutableStateOf(currentStatus.weekly) }
    var retention by remember { mutableStateOf(currentStatus.keep) }
    var cleanupConsentAccount by remember {
        mutableStateOf(selectedAccount?.takeIf {
            currentStatus.enabled && currentStatus.allowCleanup &&
                BackupRetentionPolicy.isConsentForAccount(scheduler.scheduledAccount(), it)
        })
    }
    fun cleanupAllowedFor(account: String?): Boolean =
        BackupRetentionPolicy.isConsentForAccount(cleanupConsentAccount, account)
    val allowCleanup = cleanupAllowedFor(selectedAccount)
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var pendingTemp by remember { mutableStateOf<File?>(null) }
    var preview by remember { mutableStateOf<BackupPreview?>(null) }
    var legacyRequired by remember { mutableStateOf(false) }
    var protectedRestore by remember { mutableStateOf(false) }
    var protectManual by remember { mutableStateOf(false) }
    var passwordTarget by remember { mutableStateOf<String?>(null) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var pendingLocalPassword by remember { mutableStateOf<CharArray?>(null) }
    var legacyInput by remember { mutableStateOf("") }
    var legacyKey by remember { mutableStateOf<CharArray?>(null) }
    var restartNeeded by remember { mutableStateOf(false) }
    var screenActive by remember { mutableStateOf(true) }

    fun task(action: String = "العملية", success: String? = null, work: suspend () -> Unit) {
        if (busy) return
        busy = true
        issue = null
        notice = null
        scope.launch {
            try {
                work()
                if (success != null) notice = success
            } catch (cancelled: CancellationException) { throw cancelled } 
            catch (e: Exception) {
                if (e is com.najimwifi.app.backup.DriveHttpException && e.status == 401) {
                    token = null
                    versions = emptyList()
                    versionsRequested = false
                    authIssue = "انتهت صلاحية الاتصال بـ Google Drive؛ أعد الربط."
                }
                issue = "فشل $action: " + backupFailureMessage(e)
            } 
            finally {
                busy = false
                currentStatus = scheduler.status()
            }
        }
    }

    fun changeCleanupConsent(approved: Boolean) {
        if (approved) {
            if (!busy && !authorizing && token != null) cleanupConsentAccount = selectedAccount
        } else {
            cleanupConsentAccount = null
            try {
                scheduler.revokeCleanupConsent()
            } catch (failure: Exception) {
                issue = failure.message ?: "تعذر إلغاء إذن التنظيف"
            } finally {
                currentStatus = scheduler.status()
            }
        }
    }

    fun updateSchedule(enabled: Boolean) {
        if (busy || manualAuthorizing || (enabled && session.checking.value)) return
        issue = null
        notice = null
        if (!enabled) {
            cleanupConsentAccount = null
            try {
                scheduler.disable()
                currentStatus = scheduler.status()
                scheduleExpanded = false
                notice = "تم إيقاف النسخ المجدول"
            } catch (failure: Exception) { issue = failure.message ?: "تعذر إيقاف النسخ المجدول" }
            return
        }
        try {
            require(token != null) { "اتصل بحساب Google Drive قبل تفعيل الجدولة" }
            val account = requireNotNull(selectedAccount)
            val cleanup = cleanupAllowedFor(account)
            scheduler.enable(weekly, retention, cleanup, account)
            currentStatus = scheduler.status()
            scheduleExpanded = true
            issue = null
            notice = if (cleanup) "تم تفعيل النسخ؛ التنظيف يقتصر على الصيغة الجديدة" else "تم تفعيل النسخ دون حذف الإصدارات القديمة"
        } catch (failure: Exception) { issue = failure.message ?: "تعذر تفعيل النسخ المجدول" }
    }

    fun verifyConnection(access: String, account: String?) {
        if (!screenActive || account == null || selectedAccount != account) return
        token = null
        authIssue = null
        versions = emptyList()
        versionsRequested = false
        if (busy || selectedAccount.isNullOrBlank()) {
            manualAuthorizing = false
            authIssue = "لم يُتحقق من اتصال Drive بسبب عملية أخرى. أعد الربط بعد انتهائها."
            return
        }
        manualAuthorizing = true
        task("الاتصال بـ Google Drive") {
            try {
                drive.verifyAccess(access)
                if (selectedAccount != account) return@task
                token = access
                notice = "تم الاتصال بـ Google Drive بنجاح"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // A granted OAuth token alone does not prove Drive is reachable.
                // Keep a safe, actionable failure visible even after the result dialog closes.
                authIssue = driveVerificationFailure(failure)
                throw failure
            } finally { manualAuthorizing = false }
        }
    }

    fun clearPending() {
        legacyRequired = false
        protectedRestore = false
        legacyInput = ""
        legacyKey?.fill('\u0000')
        legacyKey = null
        preview = null
        pendingUri = null
        pendingTemp?.delete()
        pendingTemp = null
    }

    suspend fun inspectSelected(uri: Uri) {
        when (LegacyBackupAccess.detect(context, uri)) {
            BackupKind.PORTABLE -> {
                val inspected = local.inspectBackup(uri)
                pendingUri = uri
                preview = inspected
            }
            BackupKind.PROTECTED -> {
                pendingUri = uri
                protectedRestore = true
                legacyRequired = true
            }
            BackupKind.LEGACY_ENCRYPTED -> {
                pendingUri = uri
                val saved = LegacyBackupAccess.savedCredential(context)
                if (saved != null) {
                    try {
                        val inspected = local.inspectBackup(uri, saved)
                        legacyKey = saved.copyOf()
                        preview = inspected
                        return
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // A prior schedule may have used another credential.
                        // Never treat this as successful validation.
                    } finally { saved.fill('\u0000') }
                }
                legacyRequired = true
            }
        }
    }

    val authorizeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { outcome: ActivityResult ->
        manualAuthorizing = false
        // Google's returned Intent may contain an ApiException status even if resultCode is not OK.
        // Never emit the Intent or the access token to the diagnostics log.
        if (outcome.data != null) {
            runCatching { authorization.finishAuthorization(outcome.data) }
                .onSuccess {
                    NajimDiagnostics.driveAuthorization("authorized", activityCode = outcome.resultCode)
                    verifyConnection(it, selectedAccount)
                }
                .onFailure { error ->
                    token = null
                    authIssue = authorization.describeError(error)
                    issue = authIssue
                    NajimDiagnostics.driveAuthorization("failed", outcome.resultCode, authorization.statusCode(error))
                }
        } else {
            token = null
            authIssue = if (outcome.resultCode == Activity.RESULT_CANCELED) {
                authorization.canceledMessage()
            } else if (BuildConfig.DEBUG) {
                "تعذر استلام نتيجة تفويض Google (resultCode=${outcome.resultCode}). راجع سجل التشخيص."
            } else {
                "تعذر ربط Google Drive. أعد المحاولة."
            }
            issue = authIssue
            NajimDiagnostics.driveAuthorization("canceled", activityCode = outcome.resultCode)
        }
    }

    fun beginAuthorization(accountName: String) {
        if (busy) return
        authIssue = null
        issue = null
        notice = null
        token = null
        versions = emptyList()
        versionsRequested = false
        manualAuthorizing = true
        NajimDiagnostics.driveAuthorization("requested")
        authorization.authorize(
            accountName = accountName,
            resolve = { request ->
                if (!screenActive) return@authorize
                NajimDiagnostics.driveAuthorization("consent_opened")
                runCatching { authorizeLauncher.launch(request) }
                    .onFailure { error ->
                        manualAuthorizing = false
                        token = null
                        authIssue = authorization.describeError(error)
                        issue = authIssue
                        NajimDiagnostics.driveAuthorization("failed", googleCode = authorization.statusCode(error))
                    }
            },
            success = {
                if (!screenActive) return@authorize
                manualAuthorizing = false
                NajimDiagnostics.driveAuthorization("authorized")
                verifyConnection(it, accountName)
            },
            failure = { description, googleCode ->
                if (!screenActive) return@authorize
                manualAuthorizing = false
                token = null
                authIssue = description
                issue = authIssue
                NajimDiagnostics.driveAuthorization("failed", googleCode = googleCode)
            }
        )
    }

    val chooseAccountLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { outcome ->
        manualAuthorizing = false
        if (outcome.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val accountName = outcome.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        val accountType = outcome.data?.getStringExtra(AccountManager.KEY_ACCOUNT_TYPE)
        if (accountName.isNullOrBlank() || accountType != "com.google") {
            issue = "تعذر تحديد حساب Google صالح؛ أعد المحاولة."
            return@rememberLauncherForActivityResult
        }
        // Never silently redirect a scheduled backup to a different account.
        if (scheduler.status().enabled && scheduler.scheduledAccount() != accountName) {
            issue = "أوقف النسخ المجدول الحالي أولًا، ثم اختر الحساب الجديد وأعد تفعيله بعد التحقق."
            return@rememberLauncherForActivityResult
        }
        try {
            if (selectedAccount != accountName) {
                cleanupConsentAccount = null
                scheduler.revokeCleanupConsent()
                currentStatus = scheduler.status()
            }
            authorization.rememberSelectedAccount(accountName)
            selectedAccount = accountName
            beginAuthorization(accountName)
        } catch (_: Exception) {
            issue = "تعذر حفظ الحساب المختار؛ أعد المحاولة."
        }
    }

    fun chooseAccount() {
        if (busy || authorizing) return
        manualAuthorizing = true
        runCatching { chooseAccountLauncher.launch(authorization.accountPickerIntent()) }
            .onFailure {
                manualAuthorizing = false
                issue = "تعذر فتح نافذة اختيار حساب Google. تحقق من خدمات Google Play."
            }
    }

    fun clearNewPassword() {
        passwordTarget = null
        newPassword = ""
        confirmPassword = ""
    }

    fun uploadManual(password: CharArray?) {
        if (busy || authorizing || token == null || selectedAccount == null) {
            password?.fill('\u0000')
            issue = "اتصل بحساب Google Drive قبل الرفع"
            return
        }
        task("الرفع إلى Google Drive") {
            try {
                    val access = requireNotNull(token)
                    val account = requireNotNull(selectedAccount)
                    val dir = File(context.cacheDir, "backup_uploads").apply { require(isDirectory || mkdirs()) }
                    val archive = File.createTempFile("sending_", ".njbak", dir)
                    try {
                        if (password == null) local.createBackup(Uri.fromFile(archive))
                        else local.createProtectedBackup(Uri.fromFile(archive), password)
                        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(ZoneOffset.UTC).format(Instant.now())
                        val identifier = UUID.randomUUID().toString().take(8)
                        val name = if (password == null) "Najim_${stamp}_${identifier}_portable.njbak"
                            else "Najim_${stamp}_${identifier}_protected.njbak"
                        drive.upload(access, archive, name)
                        notice = if (password == null && selectedAccount == account && cleanupAllowedFor(account)) {
                            runCatching { drive.prune(access, retention) }.fold(
                                onSuccess = { "تم الرفع؛ حُذف $it من الإصدارات الأقدم حسب اختيارك" },
                                onFailure = { "تم الرفع بنجاح؛ تعذر تنظيف الإصدارات القديمة" }
                            )
                        } else { "تم الرفع بنجاح؛ لم تُحذف أي نسخة قديمة" }
                        try { if (versionsRequested) versions = drive.list(access) } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) { notice = notice.orEmpty() + "؛ تعذر تحديث قائمة النسخ" }
                    } finally { archive.delete() }
            } finally { password?.fill('\u0000') }
        }
    }

    val createLocal = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) task("التصدير المحلي", "تم تصدير النسخة الاحتياطية وحفظها على الهاتف بنجاح") {
            local.createBackup(uri)
        } else notice = "أُلغي التصدير؛ لم تُنشأ نسخة جديدة"
    }

    // Never downgrade a protected export if the Activity was recreated.
    val createProtectedLocal = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val password = pendingLocalPassword
        pendingLocalPassword = null
        if (uri == null) {
            password?.fill('\u0000')
            notice = "أُلغي التصدير؛ لم تُنشأ نسخة جديدة"
        } else if (password == null || busy) {
            password?.fill('\u0000')
            issue = "تعذر إكمال النسخة المحمية؛ لم تُكتب بيانات. أعد التصدير بكلمة المرور."
        } else task("التصدير المحلي المحمي", "تم تصدير النسخة المحمية بنجاح") {
            try { local.createProtectedBackup(uri, password) }
            finally { password.fill('\u0000') }
        }
    }

    val openLocal = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) task("فحص النسخة المحلية") {
            clearPending()
            inspectSelected(uri)
        } else notice = "أُلغي اختيار النسخة؛ لم تتغير البيانات"
    }

    DisposableEffect(Unit) {
        screenActive = true
        onDispose {
        screenActive = false
        manualAuthorizing = false
        legacyKey?.fill('\u0000'); pendingTemp?.delete()
        pendingLocalPassword?.fill('\u0000')
    } }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        if (showTitle) Text("النسخ الاحتياطي والاستعادة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        
        Text("النسخ اليدوية دون كلمة مرور افتراضيًا. احتفظ بالملفات غير المحمية في مكان آمن؛ من يحصل عليها يستطيع قراءة بياناتها. تبقى قاعدة بيانات التطبيق مشفرة.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().toggleable(value = protectManual, enabled = !busy && !manualAuthorizing,
            role = Role.Checkbox, onValueChange = { protectManual = it }).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Checkbox(checked = protectManual, onCheckedChange = null)
            Text("حماية النسخة اليدوية بكلمة مرور (الهاتف أو Drive)", Modifier.weight(1f))
        }
        Text("النسخ المجدولة تبقى دون كلمة مرور. لا تُحذف النسخ المحمية تلقائيًا.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (busy || manualAuthorizing) {
            androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("جارٍ تنفيذ العملية...", style = MaterialTheme.typography.bodyMedium)
        }
        OutlinedButton(
            enabled = !busy && !manualAuthorizing,
            onClick = {
                try {
                    val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(ZoneOffset.UTC).format(Instant.now())
                    if (protectManual) passwordTarget = "local"
                    else createLocal.launch("Najim_${timestamp}.njbak")
                } catch (e: Exception) { issue = e.message }
            }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
        ) { Text("تصدير نسخة احتياطية إلى الهاتف", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
        
        OutlinedButton(
            enabled = !busy && !manualAuthorizing, onClick = { openLocal.launch(arrayOf("*/*")) },
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
        ) { Text("استرداد نسخة من الهاتف", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Text("Google Drive — مجلد التطبيق المخفي", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        DriveConnectionStatusCard(
            authorizing = authorizing,
            verifying = session.checking.value || (authorizing && busy),
            verified = token != null,
            hasFailure = authIssue != null,
            versionCount = if (versionsRequested) versions.size else null
        )
        selectedAccount?.let {
            Text("الحساب المختار: $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedButton(
            enabled = !busy && !authorizing,
            onClick = ::chooseAccount,
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
        ) { Text("تغيير حساب Google", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
        if (currentStatus.enabled) {
            Text("لتغيير حساب النسخ المجدول، أوقف الجدولة أولًا ثم اربط الحساب الجديد. لن تُحذف النسخ السابقة.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        
        if (token == null || authorizing) FilledTonalButton(
            enabled = !busy && !authorizing,
            onClick = {
                val accountName = selectedAccount
                if (accountName == null) chooseAccount() else beginAuthorization(accountName)
            }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.Cloud, null)
            Text(
                if (session.checking.value || (authorizing && busy)) "  جارٍ التحقق من الاتصال..." else if (authorizing) "  جارٍ طلب تفويض Google..." else "  الاتصال بـ Google Drive",
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold
            )
        }
        authIssue?.let { message ->
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer, border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(message, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                    if (BuildConfig.DEBUG) {
                        Text("سيبقى هذا التشخيص ظاهرًا حتى المحاولة التالية. يمكنك أيضًا نسخ سجل التشخيص من الإعدادات دون بيانات حساب Google.",
                            color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        
        if (BuildConfig.DEBUG && authIssue != null && installedSha1 != null) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, border = najimCardBorder()) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("بصمة SHA-1 لشهادة توقيع هذا التطبيق المثبت", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(installedSha1, style = MaterialTheme.typography.bodySmall)
                    OutlinedButton(onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Najimwifi APK SHA-1", installedSha1))
                        notice = "تم نسخ بصمة SHA-1 الخاصة بالتطبيق المثبت"
                    }) { Text("نسخ بصمة SHA-1") }
                    Text("سجّل هذه البصمة في Google Auth Platform → Clients مع الحزمة com.najimwifi.app. إصدار Release أو نسخة Google Play قد يحملان بصمة مختلفة.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Button(
            enabled = !busy && !authorizing && token != null,
            onClick = {
                if (protectManual) passwordTarget = "drive" else uploadManual(null)
            }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Icon(Icons.Rounded.CloudUpload, null)
            Text("  إنشاء نسخة الآن ورفعها إلى Drive", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        
        OutlinedButton(
            enabled = !busy && !authorizing && token != null, onClick = { task("عرض النسخ في Google Drive") { versions = drive.list(requireNotNull(token)); versionsRequested = true; notice = if (versions.isEmpty()) "تم الاتصال بنجاح؛ لا توجد نسخ محفوظة" else "تم تحميل قائمة النسخ بنجاح: ${versions.size}" } },
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.Cloud, null)
            Text("  عرض إصدارات النسخ في Drive", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }

        versions.forEach { item ->
            Card(
                Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = najimCardBorder()
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(when {
                        BackupRetentionPolicy.isMarkedProtected(item.name) -> "نسخة محمية بكلمة مرور — خارج التنظيف التلقائي"
                        BackupRetentionPolicy.isMarkedPortable(item.name) -> "نسخة جديدة — دون عبارة"
                        else -> "نسخة سابقة — محمية من التنظيف التلقائي"
                    }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("الحجم: ${item.size} بايت | ${item.createdTime}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(
                        enabled = !busy && !authorizing && token != null, 
                        onClick = {
                            task("تنزيل وفحص نسخة Google Drive") {
                                clearPending()
                                val file = drive.download(requireNotNull(token), item)
                                try {
                                    val uri = Uri.fromFile(file)
                                    inspectSelected(uri)
                                    pendingTemp = file
                                } catch (error: Exception) {
                                    file.delete()
                                    throw error
                                }
                            }
                        }, shape = RoundedCornerShape(12.dp)
                    ) { Text("تنزيل هذا الإصدار ومعاينة استعادته", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold) }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).clickable { scheduleExpanded = !scheduleExpanded }) {
                Text("النسخ الاحتياطي المجدول", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(if (currentStatus.enabled) "الحالة: مفعّل" else "الحالة: متوقف", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { scheduleExpanded = !scheduleExpanded }) { Icon(Icons.Rounded.ExpandMore, contentDescription = "إظهار خيارات الجدولة") }
            Switch(checked = currentStatus.enabled, enabled = !busy && !manualAuthorizing && (currentStatus.enabled || !session.checking.value), onCheckedChange = ::updateSchedule)
        }
        
        AnimatedVisibility(visible = scheduleExpanded) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("التكرار", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !weekly, onClick = { weekly = false }, modifier = Modifier.weight(1f), label = { Text("يومي") }, leadingIcon = if (!weekly) ({ Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) }) else null)
                    FilterChip(selected = weekly, onClick = { weekly = true }, modifier = Modifier.weight(1f), label = { Text("أسبوعي") }, leadingIcon = if (weekly) ({ Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) }) else null)
                }
                Text("عدد الإصدارات المحفوظة في Drive", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(3, 5, 10, 20).forEach { count ->
                        FilterChip(selected = retention == count, onClick = { retention = count }, label = { Text(count.toString()) }, leadingIcon = if (retention == count) ({ Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) }) else null)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().toggleable(
                        value = allowCleanup,
                        enabled = !authorizing && (allowCleanup || (!busy && token != null)),
                        role = Role.Checkbox,
                        onValueChange = ::changeCleanupConsent
                    ).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(checked = allowCleanup, onCheckedChange = null)
                    Text("أوافق على تنظيف النسخ الجديدة في الحساب المختار فقط بعد نجاح الرفع، مع إبقاء آخر $retention نسخ جديدة. جميع النسخ السابقة محمية.", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
                if (currentStatus.enabled && (allowCleanup != currentStatus.allowCleanup || retention != currentStatus.keep || weekly != currentStatus.weekly)) {
                    Text("توجد تغييرات غير محفوظة في إعدادات الجدولة.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                Text(currentStatus.result, style = MaterialTheme.typography.bodyMedium)
                Button(
                    enabled = !busy && !authorizing && token != null, onClick = { updateSchedule(true) },
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) { Text(if (currentStatus.enabled) "حفظ إعدادات الجدولة" else "تفعيل النسخ المجدول", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
            }
        }
        
        TextButton(onClick = { currentStatus = scheduler.status() }) { Text("تحديث حالة آخر نسخة", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
        
        if (restartNeeded) { Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.tertiaryContainer) { Text("نجحت الاستعادة. أغلق التطبيق وافتحه مجددًا لتحديث جميع الشاشات.", modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onTertiaryContainer, style = MaterialTheme.typography.bodyMedium) } }
    }

    passwordTarget?.let { target ->
        AlertDialog(
            onDismissRequest = ::clearNewPassword,
            title = { Text("حماية النسخة بكلمة مرور") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("استخدم كلمة مرور مستقلة من 12 إلى 256 حرفًا. لا يمكن استعادة كلمة المرور إذا فُقدت.")
                    OutlinedTextField(value = newPassword, onValueChange = { newPassword = it.take(256) },
                        label = { Text("كلمة مرور النسخة") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    OutlinedTextField(value = confirmPassword, onValueChange = { confirmPassword = it.take(256) },
                        label = { Text("تأكيد كلمة المرور") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    if (confirmPassword.isNotEmpty() && newPassword != confirmPassword)
                        Text("كلمتا المرور غير متطابقتين", color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && !manualAuthorizing && (target == "local" || !session.checking.value) && newPassword.length in 12..256 &&
                    newPassword.isNotBlank() && newPassword == confirmPassword, onClick = {
                    val secret = newPassword.toCharArray()
                    clearNewPassword()
                    if (target == "local") {
                        pendingLocalPassword?.fill('\u0000')
                        pendingLocalPassword = secret
                        try {
                            val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(ZoneOffset.UTC).format(Instant.now())
                            createProtectedLocal.launch("Najim_${stamp}_protected.njbak")
                        } catch (_: Exception) {
                            pendingLocalPassword?.fill('\u0000')
                            pendingLocalPassword = null
                            issue = "تعذر فتح نافذة حفظ النسخة المحمية"
                        }
                    } else uploadManual(secret)
                }) { Text("متابعة") }
            },
            dismissButton = { TextButton(onClick = ::clearNewPassword) { Text("إلغاء") } }
        )
    }

    val feedback = issue ?: notice
    if (backupDialogRoute(legacyRequired, preview != null, feedback != null, busy, manualAuthorizing) == BackupDialogRoute.LEGACY) {
        AlertDialog(
            onDismissRequest = { if (!busy) clearPending() },
            title = { Text(if (protectedRestore) "نسخة محمية بكلمة مرور" else "نسخة قديمة مشفرة", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (protectedRestore) "أدخل كلمة مرور هذه النسخة المحمية. لا تستخدم كلمة دخول التطبيق." else "لم يتوفر مفتاح صالح محفوظ على هذا الجهاز. أدخل العبارة الأصلية لهذه النسخة القديمة فقط.")
                    OutlinedTextField(
                        value = legacyInput,
                        onValueChange = { legacyInput = it.take(256) },
                        enabled = !busy,
                        singleLine = true,
                        label = { Text(if (protectedRestore) "كلمة مرور النسخة" else "العبارة الأصلية للنسخة القديمة") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (busy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && legacyInput.isNotEmpty(), onClick = {
                    val entered = legacyInput.toCharArray()
                    legacyInput = ""
                    task("فتح النسخة المشفرة") {
                        try {
                            val inspected = local.inspectBackup(requireNotNull(pendingUri), entered)
                            legacyKey = entered.copyOf()
                            legacyRequired = false
                            preview = inspected
                        } finally { entered.fill('\u0000') }
                    }
                }) { Text("فتح النسخة") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = {
                clearPending()
                notice = "أُلغي الاسترداد؛ لم تتغير البيانات"
            }) { Text("إلغاء") } }
        )
    }

    preview?.takeIf { backupDialogRoute(legacyRequired, true, feedback != null, busy, manualAuthorizing) == BackupDialogRoute.PREVIEW }?.let { ready ->
        AlertDialog(
            onDismissRequest = { if (!busy) clearPending() },
            title = { Text("تم فحص النسخة بنجاح — معاينة الاسترداد", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, border = najimCardBorder()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("المعرّف: ${ready.manifest.backupId}", style = MaterialTheme.typography.bodyMedium)
                            Text("تاريخ النسخة: ${java.time.Instant.ofEpochMilli(ready.manifest.createdAtMillis)}", style = MaterialTheme.typography.bodyMedium)
                            Text("العملاء: ${ready.totalCustomers} | الباقات: ${ready.manifest.tableCounts["packages"] ?: 0L}", style = MaterialTheme.typography.bodyMedium)
                            Text("القيود: ${ready.totalFinancialEntries}", style = MaterialTheme.typography.bodyMedium)
                            Text("الحركات: ${ready.totalCardMovements} | المحاسبات: ${ready.totalSettlements}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (busy) {
                        androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text("جارٍ استرداد البيانات...")
                    }
                    Text(if (ready.includesPreferences) "تحتوي النسخة على اسم المنشأة وإعدادات متوافقة مع هذا الإصدار." else "نسخة قديمة: تحتوي على قاعدة البيانات فقط؛ ستبقى إعدادات هذا الجهاز دون تغيير.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer, border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))) {
                        Text("ستُستبدل بيانات المشروع الحالية بالكامل. تُنشأ نسخة إنقاذ مشفرة أولًا. لن تتغير كلمة دخول التطبيق أو مفتاح SQLCipher أو صلاحيات Google. قد تتطلب الإعدادات إعادة فتح التطبيق لتحديث الواجهات.", modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        task("استرداد النسخة") {
                            val secret = legacyKey?.copyOf()
                            val result = try {
                                if (secret == null) local.restoreBackup(requireNotNull(pendingUri), ready, confirmed = true)
                                else local.restoreLegacyBackup(requireNotNull(pendingUri), secret, ready, confirmed = true)
                            } finally { secret?.fill('\u0000') }
                            restartNeeded = result.restartRequired
                            clearPending()
                            notice = "تم استرداد البيانات بنجاح وحفظ نسخة إنقاذ مشفرة. أغلق التطبيق وافتحه مجددًا، ثم صدّر نسخة جديدة حسب اختيارك."
                        }
                    }
                ) { Text("تأكيد الاستعادة", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { clearPending(); notice = "أُلغي الاسترداد؛ لم تتغير البيانات" }) { Text("إلغاء", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) } },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

    if (feedback != null && backupDialogRoute(legacyRequired, preview != null, true, busy, manualAuthorizing) == BackupDialogRoute.FEEDBACK) {
        BackupFeedbackDialog(feedback, issue != null, onDismiss = { issue = null; notice = null })
    }
}

