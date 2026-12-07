package com.najimwifi.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.najimwifi.app.domain.model.ManualBalanceRequest
import com.najimwifi.app.domain.model.adjustedBalance
import java.util.UUID

@Composable
fun ManualBalanceDialog(
    customerId: String,
    row: HomePackageBalance,
    allowIncrease: Boolean,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: (ManualBalanceRequest) -> Unit
) {
    val captured = remember(customerId, row.pkg.id) { row }
    var increase by rememberSaveable(customerId, row.pkg.id) { mutableStateOf("") }
    var decrease by rememberSaveable(customerId, row.pkg.id) { mutableStateOf("") }
    var operationId by rememberSaveable(customerId, row.pkg.id) { mutableStateOf(UUID.randomUUID().toString()) }
    var submitted by remember { mutableStateOf(false) }
    LaunchedEffect(busy, error) { if (!busy && error != null) submitted = false }
    val inc = if (increase.isEmpty()) 0L else increase.toLongOrNull()
    val dec = if (decrease.isEmpty()) 0L else decrease.toLongOrNull()
    val result = if (inc != null && dec != null && (allowIncrease || inc == 0L)) {
        runCatching { adjustedBalance(captured.quantity, inc, dec) }.getOrNull()
    } else null
    val editable = !busy && !submitted
    AlertDialog(
        onDismissRequest = { if (editable) onDismiss() },
        title = { Text("تعديل عدد الكروت — ${captured.pkg.name}") },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("عدد الكروت الحالية")
                        Text(captured.quantity.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(increase, { increase = asciiNumberInput(it); decrease = ""; operationId = UUID.randomUUID().toString() },
                        modifier = Modifier.weight(1f).testTag("site-manual-increase"), placeholder = { Text("زيادة") },
                        enabled = editable && allowIncrease, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(decrease, { decrease = asciiNumberInput(it); increase = ""; operationId = UUID.randomUUID().toString() },
                        modifier = Modifier.weight(1f).testTag("site-manual-decrease"), placeholder = { Text("نقصان") },
                        enabled = editable, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
                if (result != null) Text("العدد بعد التعديل: $result", fontWeight = FontWeight.Bold)
                else if (increase.isNotEmpty() || decrease.isNotEmpty()) Text("أدخل عددًا صحيحًا لا يتجاوز الرصيد أو النطاق المسموح", color = MaterialTheme.colorScheme.error)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = editable && result != null, onClick = {
                if (editable && result != null && inc != null && dec != null) {
                    submitted = true
                    onConfirm(ManualBalanceRequest(operationId, customerId, captured.pkg.id,
                        captured.quantity, captured.toSnapshot(), inc, dec, confirmed = true))
                }
            }) { Text(if (busy) "جارٍ الحفظ" else "تأكيد") }
        },
        dismissButton = { TextButton(enabled = editable, onClick = onDismiss) { Text("إلغاء") } }
    )
}
