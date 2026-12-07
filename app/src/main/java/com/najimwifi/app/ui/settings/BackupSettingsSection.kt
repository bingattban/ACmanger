package com.najimwifi.app.ui.settings

import com.najimwifi.app.ui.common.TRANSIENT_FEEDBACK_MILLIS
import com.najimwifi.app.ui.theme.softOutlinedTextFieldColors

import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore

import android.app.Activity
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.najimwifi.app.backup.BackupPreview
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
import kotlinx.coroutines.delay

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

    var phrase by remember { mutableStateOf("") }
    var repeatPhrase by remember { mutableStateOf("") }
    var phraseVisible by remember { mutableStateOf(false) }
    var repeatVisible by remember { mutableStateOf(false) }
    var token by remember { mutableStateOf<String?>(null) }
    var authIssue by remember { mutableStateOf<String?>(null) }
    var authorizing by remember { mutableStateOf(false) }
    var issue by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var versions by remember { mutableStateOf<List<DriveBackupVersion>>(emptyList()) }
    var currentStatus by remember { mutableStateOf(scheduler.status()) }
    var scheduleExpanded by remember { mutableStateOf(currentStatus.enabled) }
    var weekly by remember { mutableStateOf(currentStatus.weekly) }
    var retention by remember { mutableStateOf(currentStatus.keep) }
    var allowCleanup by remember { mutableStateOf(currentStatus.allowCleanup) }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var pendingTemp by remember { mutableStateOf<File?>(null) }
    var preview by remember { mutableStateOf<BackupPreview?>(null) }
    var restoreAnswer by remember { mutableStateOf("") }
    var restartNeeded by remember { mutableStateOf(false) }

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(TRANSIENT_FEEDBACK_MILLIS)
            notice = null
        }
    }
    LaunchedEffect(issue) {
        if (issue != null) {
            delay(TRANSIENT_FEEDBACK_MILLIS)
            issue = null
        }
    }

    fun requirePhrase() {
        require(phrase.length in 12..256 && phrase == repeatPhrase) {
            "اكتب عبارة استرداد من 12 حرفًا على الأقل، وكررها للتأكيد"
        }
    }

    fun task(success: String? = null, work: suspend () -> Unit) {
        if (busy) return
        busy = true
        issue = null
        notice = null
        scope.launch {
            try {
                work()
                if (success != null) notice = success
            } catch (cancelled: CancellationException) { throw cancelled } 
            catch (e: Exception) { issue = e.message ?: "تعذر إكمال عملية النسخ" } 
            finally {
                busy = false
                currentStatus = scheduler.status()
            }
        }
    }

    fun changeCleanupConsent(approved: Boolean) {
        if (approved) { allowCleanup = true } 
        else {
            try {
                scheduler.revokeCleanupConsent()
                currentStatus = scheduler.status()
                allowCleanup = false
            } catch (failure: Exception) {
                allowCleanup = currentStatus.allowCleanup
                issue = failure.message ?: "تعذر إلغاء إذن التنظيف"
            }
        }
    }

    fun updateSchedule(enabled: Boolean) {
        if (busy) return
        if (!enabled) {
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
            requirePhrase()
            val secret = phrase.toCharArray()
            try { scheduler.enable(secret, weekly, retention, allowCleanup) } finally { secret.fill('\u0000') }
            currentStatus = scheduler.status()
            scheduleExpanded = true
            issue = null
            notice = if (allowCleanup) "تم تفعيل النسخ مع موافقة حذف الأقدم" else "تم تفعيل النسخ دون حذف الإصدارات القديمة"
        } catch (failure: Exception) { issue = failure.message ?: "تعذر تفعيل النسخ المجدول" }
    }

    val authorizeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { outcome: ActivityResult ->
        authorizing = false
        // Google's returned Intent may contain an ApiException status even if resultCode is not OK.
        // Never emit the Intent or the access token to the diagnostics log.
        if (outcome.data != null) {
            runCatching { authorization.finishAuthorization(outcome.data) }
                .onSuccess {
                    token = it
                    authIssue = null
                    NajimDiagnostics.driveAuthorization("authorized", activityCode = outcome.resultCode)
                    notice = "تم تفويض الوصول إلى مجلد التطبيق في Drive"
                }
                .onFailure { error ->
                    token = null
                    authIssue = authorization.describeError(error)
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
            NajimDiagnostics.driveAuthorization("canceled", activityCode = outcome.resultCode)
        }
    }

    val createLocal = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) task("حُفظت النسخة المحلية المشفرة") {
            requirePhrase()
            val chars = phrase.toCharArray()
            try { local.createBackup(uri, chars) } finally { chars.fill('\u0000') }
        }
    }

    val openLocal = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) task {
            require(phrase.length >= 12) { "أدخل عبارة استرداد النسخة أولًا" }
            pendingUri = uri
            pendingTemp = null
            val chars = phrase.toCharArray()
            try { preview = local.inspectBackup(uri, chars) } finally { chars.fill('\u0000') }
        }
    }

    DisposableEffect(Unit) { onDispose { pendingTemp?.delete() } }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        if (showTitle) Text("النسخ الاحتياطي والاستعادة", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        
        OutlinedTextField(
            value = phrase, onValueChange = { phrase = it },
            label = { Text("عبارة الاسترداد") },
            leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
            trailingIcon = { IconButton(onClick = { phraseVisible = !phraseVisible }) { Icon(if (phraseVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = if (phraseVisible) "إخفاء" else "إظهار") } },
            visualTransformation = if (phraseVisible) VisualTransformation.None else PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            shape = RoundedCornerShape(12.dp), colors = softOutlinedTextFieldColors()
        )
        OutlinedTextField(
            value = repeatPhrase, onValueChange = { repeatPhrase = it },
            label = { Text("تأكيد عبارة الاسترداد للتصدير والجدولة") },
            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
            trailingIcon = { IconButton(onClick = { repeatVisible = !repeatVisible }) { Icon(if (repeatVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = if (repeatVisible) "إخفاء" else "إظهار") } },
            visualTransformation = if (repeatVisible) VisualTransformation.None else PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            shape = RoundedCornerShape(12.dp), colors = softOutlinedTextFieldColors()
        )
        OutlinedButton(
            enabled = !busy,
            onClick = {
                try {
                    requirePhrase()
                    val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(ZoneOffset.UTC).format(Instant.now())
                    createLocal.launch("Najim_${timestamp}.njbak")
                } catch (e: Exception) { issue = e.message }
            }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
        ) { Text("حفظ نسخة مشفرة على الهاتف", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
        
        OutlinedButton(
            enabled = !busy, onClick = { openLocal.launch(arrayOf("*/*")) },
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
        ) { Text("اختيار نسخة محلية لمعاينة الاستعادة", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Text("Google Drive — مجلد التطبيق المخفي", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        
        FilledTonalButton(
            enabled = !busy && !authorizing,
            onClick = {
                authIssue = null
                issue = null
                authorizing = true
                NajimDiagnostics.driveAuthorization("requested")
                authorization.authorize(
                    resolve = { request ->
                        NajimDiagnostics.driveAuthorization("consent_opened")
                        runCatching { authorizeLauncher.launch(request) }
                            .onFailure { error ->
                                authorizing = false
                                token = null
                                authIssue = authorization.describeError(error)
                                NajimDiagnostics.driveAuthorization("failed", googleCode = authorization.statusCode(error))
                            }
                    },
                    success = {
                        authorizing = false
                        token = it
                        authIssue = null
                        NajimDiagnostics.driveAuthorization("authorized")
                        notice = "صلاحية Drive جاهزة"
                    },
                    failure = { description, googleCode ->
                        authorizing = false
                        token = null
                        authIssue = description
                        NajimDiagnostics.driveAuthorization("failed", googleCode = googleCode)
                    }
                )
            }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.Cloud, null)
            Text(
                if (authorizing) "  جارٍ طلب تفويض Google..." else if (token == null) "  الاتصال بـ Google Drive" else "  تجديد تفويض Drive",
                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold
            )
        }
        authIssue?.let { message ->
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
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
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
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
            enabled = !busy && token != null,
            onClick = {
                task {
                    requirePhrase()
                    val access = requireNotNull(token)
                    val dir = File(context.cacheDir, "backup_uploads").apply { require(isDirectory || mkdirs()) }
                    val archive = File.createTempFile("sending_", ".njbak", dir)
                    val chars = phrase.toCharArray()
                    try {
                        local.createBackup(Uri.fromFile(archive), chars)
                        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(ZoneOffset.UTC).format(Instant.now())
                        val name = "Najim_${stamp}_${UUID.randomUUID().toString().take(8)}.njbak"
                        drive.upload(access, archive, name)
                        notice = if (allowCleanup) {
                            runCatching { drive.prune(access, retention) }.fold(
                                onSuccess = { "تم الرفع؛ حُذف $it من الإصدارات الأقدم حسب اختيارك" },
                                onFailure = { "تم الرفع بنجاح؛ تعذر تنظيف الإصدارات القديمة" }
                            )
                        } else { "تم الرفع بنجاح؛ لم تُحذف أي نسخة قديمة" }
                        versions = drive.list(access)
                    } finally { chars.fill('\u0000'); archive.delete() }
                }
            }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Icon(Icons.Rounded.CloudUpload, null)
            Text("  إنشاء نسخة الآن ورفعها إلى Drive", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        
        OutlinedButton(
            enabled = !busy && token != null, onClick = { task { versions = drive.list(requireNotNull(token)) } },
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.Cloud, null)
            Text("  عرض إصدارات النسخ في Drive", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }

        versions.forEach { item ->
            Card(
                Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("الحجم: ${item.size} بايت | ${item.createdTime}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(
                        enabled = !busy, 
                        onClick = {
                            task {
                                require(phrase.length >= 12) { "أدخل عبارة استرداد هذا الإصدار" }
                                val file = drive.download(requireNotNull(token), item)
                                pendingTemp?.delete()
                                pendingTemp = file
                                pendingUri = Uri.fromFile(file)
                                val chars = phrase.toCharArray()
                                try { preview = local.inspectBackup(requireNotNull(pendingUri), chars) } finally { chars.fill('\u0000') }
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
            Switch(checked = currentStatus.enabled, enabled = !busy, onCheckedChange = ::updateSchedule)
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
                    modifier = Modifier.fillMaxWidth().toggleable(value = allowCleanup, role = Role.Checkbox, onValueChange = ::changeCleanupConsent).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Checkbox(checked = allowCleanup, onCheckedChange = null)
                    Text("أوافق على حذف الإصدارات الأقدم نهائيًا بعد نجاح الرفع؛ تبقى آخر $retention نسخ مشفرة في Drive", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
                if (currentStatus.enabled && (allowCleanup != currentStatus.allowCleanup || retention != currentStatus.keep || weekly != currentStatus.weekly)) {
                    Text("توجد تغييرات غير محفوظة في إعدادات الجدولة.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                Text(currentStatus.result, style = MaterialTheme.typography.bodyMedium)
                Button(
                    enabled = !busy && token != null, onClick = { updateSchedule(true) },
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) { Text(if (currentStatus.enabled) "حفظ إعدادات الجدولة" else "تفعيل النسخ المجدول", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
            }
        }
        
        TextButton(onClick = { currentStatus = scheduler.status() }) { Text("تحديث حالة آخر نسخة", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
        
        if (busy) { Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) { Text("جارٍ تنفيذ العملية...", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        issue?.let { Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) { Text(it, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium) } }
        notice?.let { Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) { Text(it, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.bodyMedium) } }
        if (restartNeeded) { Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.tertiaryContainer) { Text("نجحت الاستعادة. أغلق التطبيق وافتحه مجددًا لتحديث جميع الشاشات.", modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onTertiaryContainer, style = MaterialTheme.typography.bodyMedium) } }
    }

    preview?.let { ready ->
        AlertDialog(
            onDismissRequest = { if (!busy) { preview = null; restoreAnswer = "" } },
            title = { Text("معاينة النسخة قبل استبدال البيانات", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("المعرّف: ${ready.manifest.backupId}", style = MaterialTheme.typography.bodyMedium)
                            Text("تاريخ النسخة: ${java.time.Instant.ofEpochMilli(ready.manifest.createdAtMillis)}", style = MaterialTheme.typography.bodyMedium)
                            Text("العملاء: ${ready.totalCustomers} | الباقات: ${ready.manifest.tableCounts["packages"] ?: 0L}", style = MaterialTheme.typography.bodyMedium)
                            Text("القيود: ${ready.totalFinancialEntries}", style = MaterialTheme.typography.bodyMedium)
                            Text("الحركات: ${ready.totalCardMovements} | المحاسبات: ${ready.totalSettlements}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Text(if (ready.includesPreferences) "تحتوي النسخة على اسم المنشأة وإعدادات التنبيهات. إشعارات الهاتف تحتاج موافقة جديدة بعد الاستعادة." else "نسخة قديمة: تحتوي على قاعدة البيانات فقط؛ ستبقى إعدادات هذا الجهاز دون تغيير.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
                        Text("ستُستبدل بيانات المشروع الحالية بالكامل. تُنشأ نسخة إنقاذ مشفرة أولًا. لن تتغير كلمة دخول التطبيق أو مفتاح SQLCipher أو صلاحيات Google. قد تتطلب الإعدادات إعادة فتح التطبيق لتحديث الواجهات.", modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                    }
                    OutlinedTextField(
                        value = restoreAnswer, onValueChange = { restoreAnswer = it },
                        label = { Text("للتأكيد اكتب: استعادة") },
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = softOutlinedTextFieldColors()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && restoreAnswer == "استعادة",
                    onClick = {
                        task {
                            val chars = phrase.toCharArray()
                            try {
                                val result = local.restoreBackup(requireNotNull(pendingUri), chars, ready, restoreAnswer)
                                restartNeeded = result.restartRequired
                                notice = "تمت الاستعادة، وحُفظت نسخة إنقاذ مشفرة داخل التطبيق"
                                preview = null
                                restoreAnswer = ""
                                pendingTemp?.delete()
                                pendingTemp = null
                            } finally { chars.fill('\u0000') }
                        }
                    }
                ) { Text("تأكيد الاستعادة", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { preview = null; restoreAnswer = "" }) { Text("إلغاء", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) } },
            shape = RoundedCornerShape(24.dp)
        )
    }
}