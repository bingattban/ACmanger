package com.najimwifi.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.najimwifi.app.domain.model.SiteHistoryRow
import com.najimwifi.app.domain.model.SiteHistoryTotals
import com.najimwifi.app.domain.model.siteHistoryTotals
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import com.najimwifi.app.domain.model.SiteHistoryRemoval
import com.najimwifi.app.domain.model.historyKey
import com.najimwifi.app.domain.model.siteDay

private val historyDate = DateTimeFormatter.ofPattern("EEEE yyyy/MM/dd HH:mm", Locale.forLanguageTag("ar"))
    .withZone(ZoneId.of("Asia/Aden"))

@Composable
fun SiteHistoryScreen(viewModel: HomeViewModel, customerId: String, onBack: () -> Unit) {
    val detailsFlow = remember(viewModel, customerId) { viewModel.observeCustomerDetails(customerId) }
    val details by detailsFlow.collectAsState()
    var rows by remember(customerId) { mutableStateOf<List<SiteHistoryRow>?>(null) }
    var failure by remember(customerId) { mutableStateOf<String?>(null) }
    var packageId by rememberSaveable(customerId) { mutableStateOf<String?>(null) }
    LaunchedEffect(viewModel, customerId) {
        viewModel.observeSiteHistory(customerId).catch {
            failure = "تعذر قراءة سجل العمليات"
        }.collect { rows = it; failure = null }
    }
    var selectedDays by remember(customerId, packageId) { mutableStateOf<Set<LocalDate>>(emptySet()) }
    var pending by remember(customerId) { mutableStateOf<SiteHistoryRemoval?>(null) }
    var busy by remember(customerId) { mutableStateOf(false) }
    var feedback by remember(customerId) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    BackHandler(enabled = busy || packageId != null) { if (!busy) packageId = null }
    val selected = details.packages.firstOrNull { it.pkg.id == packageId }
    val visible = remember(rows, packageId) {
        rows.orEmpty().filter { packageId == null || it.packageId == packageId }
    }
    val totals = remember(visible) { runCatching { siteHistoryTotals(visible) }.getOrNull() }
    val scroll = rememberScrollState()
    val selectedRows = visible.filter { it.siteDay() in selectedDays }
    pending?.let { request ->
        AlertDialog(
            onDismissRequest = { if (!busy) pending = null },
            title = { Text(if (request.packageId == null) "تصفية السجل" else "حذف الأيام المحددة") },
            text = { Text("سيتم حذف ${request.expectedKeys.size} عملية من سجل العرض وإعادة حساب العدادات. لن تتغير الأرصدة الحالية أو القيود المالية الأصلية.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    if (!busy) {
                        busy = true
                        scope.launch {
                            try {
                                viewModel.removeSiteHistory(customerId, request)
                                selectedDays = emptySet()
                                feedback = "تم تحديث السجل بنجاح"
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                feedback = error.message ?: "تعذر تحديث السجل"
                            } finally {
                                busy = false
                                pending = null
                            }
                        }
                    }
                }) { Text(if (busy) "جارٍ الحفظ" else "تأكيد") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { pending = null }) { Text("إلغاء") } }
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (selected == null) "سجل عمليات ${details.customer?.name.orEmpty()}" else "سجل ${selected.pkg.name}",
                    Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                TextButton(enabled = !busy, onClick = { if (packageId != null) packageId = null else onBack() }) { Text("رجوع") }
            }
        }
        if (failure != null || details.error != null || totals == null) {
            item { Text(failure ?: details.error ?: "تعذر حساب الإجماليات ضمن النطاق المسموح", color = MaterialTheme.colorScheme.error) }
        } else if (details.loading || rows == null) {
            item { CircularProgressIndicator() }
        } else if (details.customer == null) {
            item { Text("الموقع غير موجود") }
        } else {
            item { HistoryCounters(totals) }
            feedback?.let { message ->
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(message, Modifier.weight(1f))
                        TextButton(onClick = { feedback = null }) { Text("إغلاق") }
                    }
                }
            }
            if (packageId == null) {
                item {
                    OutlinedButton(enabled = visible.isNotEmpty() && !busy, onClick = {
                        pending = SiteHistoryRemoval(null, emptySet(), visible.map { it.historyKey() }.toSet())
                    }, modifier = Modifier.fillMaxWidth()) { Text("تصفية السجل", color = MaterialTheme.colorScheme.error) }
                }
                items(details.packages.chunked(3)) { group ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                        group.forEach { entry ->
                            val count = visible.count { it.packageId == entry.pkg.id }
                            PackageBalanceCard(
                                packageName = entry.pkg.name, displayValue = count.toString(),
                                colorArgb = entry.pkg.colorArgb, caption = "عملية",
                                onClick = { packageId = entry.pkg.id }
                            )
                        }
                    }
                }
            } else {
                if (visible.isEmpty()) item { Text("لا توجد عمليات لهذه الباقة") }
                else {
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("الأيام المحددة: ${selectedDays.size}", Modifier.weight(1f))
                            TextButton(enabled = selectedRows.isNotEmpty() && !busy, onClick = {
                                val id = packageId ?: return@TextButton
                                pending = SiteHistoryRemoval(id, selectedDays, selectedRows.map { it.historyKey() }.toSet())
                            }) { Text("حذف المحدد", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    item {
                        Row(Modifier.horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
                            Text("تحديد اليوم", Modifier.width(80.dp).padding(8.dp))
                            listOf("اليوم والتاريخ", "نوع العملية", "عدد الكروت", "الكروت المتبقية", "المبلغ المستحق")
                                .forEachIndexed { i, title -> HistoryCell(title, i, true) }
                        }
                    }
                    items(visible, key = { it.operation + ":" + it.rowId }) { row ->
                        Row(Modifier.horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
                            val day = row.siteDay()
                            Box(Modifier.width(80.dp), contentAlignment = Alignment.Center) {
                                Checkbox(
                                    checked = day in selectedDays, enabled = !busy,
                                    onCheckedChange = { checked -> selectedDays = if (checked) selectedDays + day else selectedDays - day }
                                )
                            }
                            HistoryCell(historyDate.format(Instant.ofEpochMilli(row.occurredAt)), 0)
                            HistoryCell(if (row.operation == "DELIVERY") "إضافة" else "محاسبة", 1)
                            HistoryCell(row.quantity.toString(), 2)
                            HistoryCell(row.remaining?.toString() ?: "—", 3)
                            HistoryCell(row.amountDueMinor?.toString() ?: "—", 4)
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryCounters(totals: SiteHistoryTotals) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            "مجموع الكروت المعطاة" to totals.delivered,
            "عدد الكروت المباعة" to totals.sold,
            "المبلغ المكتسب" to totals.earnedMinor
        ).forEach { (label, value) ->
            Card(Modifier.weight(1f)) {
                Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, style = MaterialTheme.typography.labelMedium)
                    Text(value.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun HistoryCell(text: String, index: Int, header: Boolean = false) {
    Text(text, modifier = Modifier.width(if (index == 0) 180.dp else 115.dp).padding(8.dp),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (header) FontWeight.Bold else FontWeight.Normal)
}
