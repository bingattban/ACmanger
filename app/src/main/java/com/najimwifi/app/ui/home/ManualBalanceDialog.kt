package com.najimwifi.app.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import com.najimwifi.app.ui.theme.najimCardBorder
import com.najimwifi.app.ui.theme.softOutlinedTextFieldColors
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
        title = { Text("تعديل عدد الكروت — ${captured.pkg.name}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) },
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow, border = najimCardBorder()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("عدد الكروت الحالية")
                        Text(captured.quantity.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(increase, { increase = asciiNumberInput(it); decrease = ""; operationId = UUID.randomUUID().toString() },
                        modifier = Modifier.weight(1f).testTag("site-manual-increase"), label = { Text("زيادة") }, placeholder = { Text("0") },
                        enabled = editable && allowIncrease, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp), colors = softOutlinedTextFieldColors())
                    OutlinedTextField(decrease, { decrease = asciiNumberInput(it); increase = ""; operationId = UUID.randomUUID().toString() },
                        modifier = Modifier.weight(1f).testTag("site-manual-decrease"), label = { Text("نقصان") }, placeholder = { Text("0") },
                        enabled = editable, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp), colors = softOutlinedTextFieldColors())
                }
                if (result != null) Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer, border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))) {
                    Text("العدد بعد التعديل: $result", modifier = Modifier.padding(12.dp),
                        fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                else if (increase.isNotEmpty() || decrease.isNotEmpty()) Text("أدخل عددًا صحيحًا لا يتجاوز الرصيد أو النطاق المسموح", color = MaterialTheme.colorScheme.error)
                error?.let {
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer, border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))) {
                        Text(it, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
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
