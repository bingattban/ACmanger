package com.najimwifi.app.ui.home

import com.najimwifi.app.ui.theme.softOutlinedTextFieldColors

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.najimwifi.app.domain.contract.SettlementCountInput
import com.najimwifi.app.domain.contract.SettlementRequest
import com.najimwifi.app.domain.model.PaymentMethod
import com.najimwifi.app.domain.model.SettlementMode
import com.najimwifi.app.domain.rules.CalculatedSettlement
import java.util.UUID

@Composable
fun SettlementDialog(
    customerId: String,
    customerName: String,
    customerLocation: String,
    packages: List<HomePackageBalance>,
    previousDebtMinor: Long,
    busy: Boolean,
    error: String?,
    previewSettlement: (SettlementRequest) -> CalculatedSettlement,
    onDismiss: () -> Unit,
    onConfirm: (SettlementRequest) -> Unit,
    initialPackageId: String? = null
) {
    val captured = remember(customerId) { packages.filter { it.quantity > 0L } }

    var mode by rememberSaveable(customerId) { mutableStateOf(SettlementMode.ONE) }
    var selectedId by rememberSaveable(customerId) { mutableStateOf(captured.firstOrNull { it.pkg.id == initialPackageId }?.pkg?.id ?: captured.firstOrNull()?.pkg?.id.orEmpty()) }
    var remainingInputs by remember(customerId) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var operationId by rememberSaveable(customerId) { mutableStateOf(UUID.randomUUID().toString()) }

    var submitted by remember(customerId) { mutableStateOf(false) }
    LaunchedEffect(error, busy) {
        if (!busy && error != null) submitted = false
    }

    val selectedPackages = if (mode == SettlementMode.ALL) captured else captured.filter { it.pkg.id == selectedId }

    fun changed() { operationId = UUID.randomUUID().toString() }

    val payment = 0L

    val completedCounts = selectedPackages.isNotEmpty() && selectedPackages.all { row ->
        val remaining = remainingInputs[row.pkg.id]?.toLongOrNull()
        remaining != null && remaining >= 0L && remaining <= row.quantity
    }

    val draft = if (completedCounts) {
        SettlementRequest(
            operationId = operationId,
            customerId = customerId,
            mode = mode,
            selectedPackageId = if (mode == SettlementMode.ONE) selectedId else null,
            counts = selectedPackages.map { row ->
                SettlementCountInput(
                    packageId = row.pkg.id,
                    expectedShopBalance = row.quantity,
                    remainingCount = remainingInputs[row.pkg.id]?.toLongOrNull(),
                    expectedPackage = row.toSnapshot()
                )
            },
            expectedPreviousDebtMinor = previousDebtMinor,
            singlePaymentMinor = payment,
            paymentMethod = PaymentMethod.UNSPECIFIED,
            paymentNote = null,
            confirmed = true
        )
    } else null

    val previewResult = remember(draft) { draft?.let { runCatching { previewSettlement(it) } } }
    val preview = previewResult?.getOrNull()
    val previewError = previewResult?.exceptionOrNull()?.message

    AlertDialog(
        onDismissRequest = { if (!busy && !submitted) onDismiss() },
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 500.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { 
            Text("محاسبة العميل", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) 
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text("العميل: $customerName", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("الموقع: $customerLocation", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }

                if (captured.isEmpty()) {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
                        Text("لا توجد كروت لدى العميل للمحاسبة.", modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    Text("اختر الفئة أو جميع الفئات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "أدخل الكروت المتبقية ليُحسب المباع والمستحق تلقائيًا.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    DialogPackageGrid(
                        packages = captured,
                        displayValue = { it.quantity.toString() },
                        caption = "كرت لديه",
                        isSelected = { row -> mode == SettlementMode.ALL || (mode == SettlementMode.ONE && row.pkg.id == selectedId) },
                        enabled = !busy && !submitted,
                        onSelect = { row ->
                            if (mode != SettlementMode.ONE || selectedId != row.pkg.id) {
                                mode = SettlementMode.ONE
                                selectedId = row.pkg.id
                                changed()
                            }
                        }
                    )
                    
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (mode != SettlementMode.ALL) {
                                mode = SettlementMode.ALL
                                selectedId = ""
                                changed()
                            }
                        },
                        enabled = !busy && !submitted,
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (mode == SettlementMode.ALL) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                            contentColor = if (mode == SettlementMode.ALL) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (mode == SettlementMode.ALL) "✓ جميع الفئات محددة" else "محاسبة جميع الفئات", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }

                    selectedPackages.forEach { row ->
                        val calculated = preview?.lines?.firstOrNull { it.packageId == row.pkg.id }
                        SettlementPackageCountRow(
                            row = row,
                            remainingValue = remainingInputs[row.pkg.id].orEmpty(),
                            enabled = !busy && !submitted,
                            sold = calculated?.sold,
                            amountDueMinor = calculated?.amountDue?.minorUnits,
                            onRemainingChanged = { value ->
                                remainingInputs = remainingInputs + (row.pkg.id to asciiNumberInput(value))
                                changed()
                            }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    preview?.let { total ->
                        Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("ملخص المحاسبة قبل التأكيد", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                Text("الكروت المباعة: ${total.lines.sumOf { it.sold }}", color = MaterialTheme.colorScheme.onSecondaryContainer)
                                Text("مستحق البيع الجديد: ${total.newAmountDue.minorUnits}", color = MaterialTheme.colorScheme.onSecondaryContainer)
                                Text("الدين السابق: ${total.previousDebt.minorUnits}", color = MaterialTheme.colorScheme.onSecondaryContainer)
                                Text("إجمالي الدين بعد المحاسبة: ${total.endingDebt.minorUnits}", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            }
                        }
                    }
                    Text(
                        "هذه العملية لحساب المبيعات فقط، ولا تسجل سدادًا ماليًا؛ تسديد الدين يتم من خيار الدفع المستقل.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    previewError?.let {
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
                            Text(it, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    error?.let {
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.errorContainer) {
                            Text(it, modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = preview != null && !busy && !submitted,
                onClick = {
                    val request = draft ?: return@Button
                    if (submitted) return@Button
                    submitted = true
                    onConfirm(request)
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) { 
                Text("تأكيد المحاسبة", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) 
            }
        },
        dismissButton = {
            TextButton(enabled = !busy && !submitted, onClick = onDismiss) {
                Text("إلغاء", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        },
        shape = RoundedCornerShape(24.dp)
    )
}

@Composable
private fun SettlementPackageCountRow(
    row: HomePackageBalance,
    remainingValue: String,
    enabled: Boolean,
    sold: Long?,
    amountDueMinor: Long?,
    onRemainingChanged: (String) -> Unit
) {
    val parsedRemaining = remainingValue.toLongOrNull()
    val remainingValid = parsedRemaining != null && parsedRemaining in 0L..row.quantity
    val invalid = remainingValue.isNotBlank() && !remainingValid
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${row.pkg.name} · لدى العميل ${row.quantity} كرت", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            OutlinedTextField(
                value = remainingValue,
                onValueChange = onRemainingChanged,
                enabled = enabled,
                label = { Text("الكروت المتبقية") },
                placeholder = { Text("من 0 إلى ${row.quantity}") },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                isError = invalid,
                supportingText = {
                    Text(if (invalid) "المتبقي يجب أن يكون بين 0 و${row.quantity}" else "عدد الكروت التي لم تُبع")
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("site-settlement-remaining-${row.pkg.id}"),
                shape = RoundedCornerShape(12.dp),
                colors = softOutlinedTextFieldColors()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { onRemainingChanged("0") }, enabled = enabled,
                    modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)
                ) { Text("بيعت كلها") }
                OutlinedButton(
                    onClick = { onRemainingChanged(row.quantity.toString()) }, enabled = enabled,
                    modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)
                ) { Text("لم يُبع شيء") }
            }
            Text("سعر المحاسبة للكرت: ${row.pkg.generalSettlementPriceMinor}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            (sold ?: if (remainingValid) row.quantity - parsedRemaining!! else null)?.let {
                Text("عدد الكروت المباعة: $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            amountDueMinor?.let { Text("المبلغ المستحق: $it", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) }
        }
    }
}