package com.najimwifi.app.ui.home

import com.najimwifi.app.ui.theme.softOutlinedTextFieldColors
import com.najimwifi.app.ui.theme.najimCardBorder
import androidx.compose.foundation.BorderStroke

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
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
import com.najimwifi.app.domain.contract.DeliveryRequest
import com.najimwifi.app.domain.model.PackageSnapshot
import java.util.UUID

internal fun asciiNumberInput(value: String): String = buildString {
    value.forEach { character ->
        val digit = Character.digit(character, 10)
        if (digit >= 0) append(digit)
    }
}

internal fun HomePackageBalance.toSnapshot() = PackageSnapshot(
    name = pkg.name,
    nominalValueMinor = pkg.nominalValueMinor,
    generalSettlementPriceMinor = pkg.generalSettlementPriceMinor,
    colorArgb = pkg.colorArgb
)

@Composable
fun DeliveryDialog(
    customerId: String,
    customerName: String,
    customerLocation: String,
    packages: List<HomePackageBalance>,
    busy: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onConfirm: (DeliveryRequest) -> Unit,
    initialPackageId: String? = null
) {
    val capturedPackages = remember(customerId) {
        packages.filter { it.pkg.isActive }
    }

    var selectedId by rememberSaveable(customerId) {
        mutableStateOf(capturedPackages.firstOrNull { it.pkg.id == initialPackageId }?.pkg?.id ?: capturedPackages.firstOrNull()?.pkg?.id.orEmpty())
    }

    var quantityText by rememberSaveable(customerId) {
        mutableStateOf("")
    }

    var operationId by rememberSaveable(customerId) {
        mutableStateOf(UUID.randomUUID().toString())
    }

    var submitted by remember(customerId) { mutableStateOf(false) }
    LaunchedEffect(error, busy) {
        if (!busy && error != null) submitted = false
    }

    val selected = capturedPackages.firstOrNull { it.pkg.id == selectedId }
    val quantity = quantityText.toLongOrNull()
    // Validate the after-balance too: never offer a submission that would
    // overflow a signed Long even if the field itself is parseable.
    val balanceAfter = if (selected != null && quantity != null && quantity > 0L) {
        runCatching { Math.addExact(selected.quantity, quantity) }.getOrNull()
    } else null
    val valid = balanceAfter != null
    val inputInvalid = quantityText.isNotBlank() && !valid

    fun changed() {
        operationId = UUID.randomUUID().toString()
    }

    AlertDialog(
        onDismissRequest = { if (!busy && !submitted) onDismiss() },
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 500.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = {
            Text(
                "إضافة كروت للعميل",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow, border = najimCardBorder()
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            "العميل: $customerName",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "الموقع: $customerLocation",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (selected == null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer, border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
                    ) {
                        Text(
                            "لا توجد باقة نشطة متاحة للتسليم",
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                } else {
                    Text(
                        "اختر فئة الكروت",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    DialogPackageGrid(
                        packages = capturedPackages,
                        displayValue = { it.pkg.nominalValueMinor.toString() },
                        caption = "قيمة الباقة",
                        isSelected = { it.pkg.id == selectedId },
                        enabled = !busy && !submitted,
                        onSelect = { row ->
                            if (selectedId != row.pkg.id) {
                                selectedId = row.pkg.id
                                quantityText = ""
                                changed()
                            }
                        }
                    )
                    Text(
                        "الرصيد الحالي للعميل: ${selected.quantity} كرت",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = quantityText,
                        onValueChange = {
                            quantityText = asciiNumberInput(it)
                            changed()
                        },
                        enabled = !busy && !submitted,
                        label = { Text("عدد الكروت المراد تسليمها") },
                        placeholder = { Text("أدخل العدد") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        isError = inputInvalid,
                        supportingText = {
                            Text(if (inputInvalid) "أدخل عددًا موجبًا ضمن الحدود المسموحة" else "يمكن إدخال الأرقام العربية أو الإنجليزية")
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("site-delivery-quantity"),
                        shape = RoundedCornerShape(12.dp),
                        colors = softOutlinedTextFieldColors()
                    )
                    balanceAfter?.let { balance ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer, border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f))
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "ملخص التسليم",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text("الكمية الجديدة: $quantity كرت", color = MaterialTheme.colorScheme.onSecondaryContainer)
                                Text(
                                    "الرصيد المتوقع بعد الإضافة: $balance كرت",
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }

                error?.let {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer, border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
                    ) {
                        Text(
                            it,
                            modifier = Modifier.padding(16.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = valid && !busy && !submitted,
                onClick = {
                    val pkg = selected ?: return@Button
                    val count = quantity ?: return@Button
                    if (submitted) return@Button
                    submitted = true
                    onConfirm(
                        DeliveryRequest(
                            operationId = operationId,
                            customerId = customerId,
                            packageId = pkg.pkg.id,
                            quantity = count,
                            expectedShopBalance = pkg.quantity,
                            expectedPackage = pkg.toSnapshot(),
                            confirmed = true
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(
                    "تأكيد الإضافة",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !busy && !submitted, onClick = onDismiss) {
                Text(
                    "إلغاء",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface
    )
}