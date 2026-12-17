package com.najimwifi.app.ui.home

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.najimwifi.app.domain.model.HistoryOperationType
import com.najimwifi.app.domain.model.SalesPeriod
import com.najimwifi.app.domain.model.reportingZone
import java.time.LocalDate

@Composable
internal fun HistoryFilterDialog(
    period: SalesPeriod, kind: HistoryOperationType, packageId: String?,
    first: LocalDate, last: LocalDate, packages: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onApply: (SalesPeriod, HistoryOperationType, String?, LocalDate, LocalDate) -> Unit
) {
    var p by remember { mutableStateOf(period) }
    var k by remember { mutableStateOf(kind) }
    var pkg by remember { mutableStateOf(packageId) }
    var from by remember { mutableStateOf(first) }
    var to by remember { mutableStateOf(last) }
    val valid = p != SalesPeriod.CUSTOM || !to.isBefore(from)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("فلاتر السجل") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            HistoryChoice("الفترة", p.label, SalesPeriod.entries.map { it.label to it }) { p = it }
            if (p == SalesPeriod.CUSTOM) {
                HistoryDateChoice("من", from) { from = it }
                HistoryDateChoice("إلى", to) { to = it }
                if (!valid) Text("تاريخ النهاية يجب ألا يسبق البداية", color = MaterialTheme.colorScheme.error)
            }
            HistoryChoice("نوع العملية", k.label, HistoryOperationType.entries.map { it.label to it }) { k = it }
            val options: List<Pair<String, String?>> = listOf("جميع الباقات" to null) + packages.map { it.second to it.first }
            HistoryChoice("الباقة", packages.firstOrNull { it.first == pkg }?.second ?: "جميع الباقات", options) { pkg = it }
            TextButton(onClick = {
                p = SalesPeriod.ALL; k = HistoryOperationType.ALL; pkg = null
                from = LocalDate.now(reportingZone); to = from
            }) { Text("إزالة الفلاتر") }
        }
    }, confirmButton = {
        TextButton(enabled = valid, onClick = { onApply(p, k, pkg, from, to) }) { Text("تطبيق") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } })
}

@Composable
private fun <T> HistoryChoice(label: String, selected: String, options: List<Pair<String, T>>, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Text(label, style = MaterialTheme.typography.labelMedium)
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text(selected) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (name, value) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { onSelect(value); expanded = false })
            }
        }
    }
}

@Composable
private fun HistoryDateChoice(label: String, date: LocalDate, onChange: (LocalDate) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(onClick = {
        DatePickerDialog(context, { _, year, month, day -> onChange(LocalDate.of(year, month + 1, day)) },
            date.year, date.monthValue - 1, date.dayOfMonth).show()
    }, modifier = Modifier.fillMaxWidth()) { Text("$label: $date") }
}
