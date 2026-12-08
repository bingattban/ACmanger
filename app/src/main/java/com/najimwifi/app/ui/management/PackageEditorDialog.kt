package com.najimwifi.app.ui.management

import com.najimwifi.app.ui.theme.softOutlinedTextFieldColors

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.luminance
import com.najimwifi.app.ui.theme.najimCardBorder
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.najimwifi.app.domain.contract.PackageDraft
import com.najimwifi.app.domain.model.Package

private val colors = listOf(
    0xFFEF5350, 0xFFEC407A, 0xFFAB47BC, 0xFF5C6BC0,
    0xFF29B6F6, 0xFF26A69A, 0xFF66BB6A, 0xFFD4E157,
    0xFFFFCA28, 0xFFFF7043, 0xFF8D6E63, 0xFF78909C
).map(Long::toInt)

@Composable
fun PackageEditorDialog(
    original: Package?, existingPackages: List<Package>, busy: Boolean,
    onDismiss: () -> Unit, onSave: (PackageDraft) -> Unit
) {
    var name by remember(original?.id) { mutableStateOf(original?.name.orEmpty()) }
    var price by remember(original?.id) { mutableStateOf(original?.nominalValueMinor?.toString().orEmpty()) }
    var color by remember(original?.id) { mutableStateOf(original?.colorArgb ?: colors.first()) }
    val amount = price.toLongOrNull()
    val duplicate = existingPackages.any { pkg ->
        pkg.id != original?.id && (
            pkg.name.trim().equals(name.trim(), ignoreCase = true) ||
                (amount != null && pkg.nominalValueMinor == amount) || pkg.colorArgb == color
        )
    }
    val valid = name.isNotBlank() && amount != null && amount > 0 && !duplicate
    
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { 
            Text(
                if (original == null) "إضافة فئة" else "تعديل الفئة",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            ) 
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("اسم الفئة") }, modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    colors = softOutlinedTextFieldColors(), shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = price,
                    onValueChange = { raw -> price = raw.mapNotNull { Character.digit(it, 10).takeIf { d -> d >= 0 }?.toString() }.joinToString("") },
                    label = { Text("قيمة الفئة") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    colors = softOutlinedTextFieldColors(), shape = RoundedCornerShape(12.dp)
                )
                Text(
                    "لون الفئة",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    colors.chunked(4).forEach { set ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            set.forEach { candidate ->
                                val unavailable = existingPackages.any { it.id != original?.id && it.colorArgb == candidate }
                                val selected = candidate == color
                                val swatch = Color(candidate)
                                val symbolColor = if (swatch.luminance() > 0.179f) Color.Black else Color.White
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .alpha(if (unavailable) 0.48f else 1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(
                                            width = if (candidate == color) 3.dp else 1.dp,
                                            color = if (candidate == color) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable(enabled = !unavailable) { color = candidate }
                                        .padding(4.dp)
                                        .background(swatch, RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) Icon(Icons.Rounded.Check, contentDescription = "محدد", tint = symbolColor, modifier = Modifier.size(20.dp))
                                    else if (unavailable) Icon(Icons.Rounded.Block, contentDescription = "مستخدم", tint = symbolColor, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                if (duplicate) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
                    ) {
                        Text(
                            "لا يسمح بتكرار الاسم أو القيمة أو اللون",
                            modifier = Modifier.padding(12.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                if (original != null && original.generalSettlementPriceMinor != original.nominalValueMinor) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = najimCardBorder()
                    ) {
                        Text(
                            "سيُوحّد السعر المستقبلي لهذه الفئة مع قيمتها الجديدة؛ أما المحاسبات القديمة فتبقى بقيمتها التاريخية.",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                enabled = valid && !busy, 
                onClick = {
                    val safeAmount = requireNotNull(amount)
                    onSave(PackageDraft(
                        name = name.trim(), nominalValueMinor = safeAmount,
                        generalSettlementPriceMinor = safeAmount, colorArgb = color
                    ))
                }
            ) { 
                Text("تأكيد", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) 
            } 
        },
        dismissButton = { 
            TextButton(enabled = !busy, onClick = onDismiss) { 
                Text("إلغاء", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) 
            } 
        },
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surface
    )
}