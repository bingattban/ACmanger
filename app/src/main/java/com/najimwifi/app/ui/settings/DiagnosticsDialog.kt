package com.najimwifi.app.ui.settings

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.najimwifi.app.diagnostics.NajimDiagnostics
import com.najimwifi.app.ui.theme.najimCardBorder

/** On-device diagnostic log independent of any external IDE or Logcat collector. */
@Composable
internal fun DiagnosticsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val saveDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { target ->
        if (target != null) {
            val success = runCatching {
                context.contentResolver.openOutputStream(target)?.use { stream ->
                    stream.write(NajimDiagnostics.snapshot().toByteArray(Charsets.UTF_8))
                } ?: error("Cannot open destination")
            }.isSuccess
            Toast.makeText(
                context,
                if (success) "تم حفظ سجل التشخيص" else "تعذر حفظ السجل",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
    val revision by NajimDiagnostics.revision.collectAsState()
    // Re-read on every new event; collection is bounded to avoid unbounded UI allocations.
    val content = remember(revision) { NajimDiagnostics.snapshot() }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("سجل أداء نجم واي فاي", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "الأحداث الخاصة بالتطبيق فقط. لعرض Logcat الكامل استخدم " +
                        "نافذة Android Logcat في بيئة التطوير.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = najimCardBorder()
                ) {
                    SelectionContainer {
                        Text(
                            content,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth()
                                .heightIn(max = 340.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(content))
            }) { Text("نسخ السجل") }
        },
        dismissButton = {
            TextButton(onClick = { saveDocument.launch("najimwifi-diagnostics.txt") }) {
                Text("حفظ TXT")
            }
            TextButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Najimwifi diagnostics")
                    putExtra(Intent.EXTRA_TEXT, content)
                }
                runCatching {
                    context.startActivity(Intent.createChooser(send, "مشاركة سجل الأداء"))
                }
            }) { Text("مشاركة") }
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}
