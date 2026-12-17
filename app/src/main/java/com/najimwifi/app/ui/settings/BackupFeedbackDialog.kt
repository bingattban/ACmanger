package com.najimwifi.app.ui.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight

internal enum class BackupDialogRoute { NONE, LEGACY, PREVIEW, FEEDBACK }

/** Never stack platform dialogs. Acknowledge results before returning to retry. */
internal fun backupDialogRoute(
    legacyRequired: Boolean,
    hasPreview: Boolean,
    hasFeedback: Boolean,
    busy: Boolean,
    authorizing: Boolean
): BackupDialogRoute = when {
    hasFeedback && !busy && !authorizing -> BackupDialogRoute.FEEDBACK
    legacyRequired -> BackupDialogRoute.LEGACY
    hasPreview -> BackupDialogRoute.PREVIEW
    else -> BackupDialogRoute.NONE
}

@Composable
internal fun BackupFeedbackDialog(message: String, failed: Boolean, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (failed) "فشلت العملية" else "نتيجة العملية", fontWeight = FontWeight.Bold) },
        text = { Text(message, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("حسنًا") } }
    )
}

internal fun backupFailureMessage(error: Exception): String = when (error) {
    is javax.crypto.AEADBadTagException -> "تعذر فك تشفير النسخة؛ كلمة المرور أو العبارة غير صحيحة أو الملف تالف."
    is java.net.UnknownHostException -> "تعذر الوصول إلى السيرفر. تحقق من اتصال الإنترنت."
    is java.net.SocketTimeoutException -> "انتهت مهلة الاتصال بالسيرفر. أعد المحاولة."
    is java.net.ConnectException -> "تعذر الاتصال بالسيرفر. أعد المحاولة."
    is java.io.EOFException -> "ملف النسخة ناقص أو تالف."
    is java.io.IOException -> error.message ?: "تعذر قراءة الملف أو الاتصال بالسيرفر."
    else -> error.message ?: "تعذر إكمال العملية. أعد المحاولة."
}
