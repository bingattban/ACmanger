package com.najimwifi.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.testTag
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
import com.najimwifi.app.ui.theme.najimCardBorder
import com.najimwifi.app.ui.theme.formatGroupedNumber
import com.najimwifi.app.ui.theme.tabularNumbers
import com.najimwifi.app.ui.theme.westernDigits

private val historyDate = DateTimeFormatter.ofPattern("EEEE yyyy/MM/dd HH:mm", Locale.forLanguageTag("ar"))
    .withZone(ZoneId.of("Asia/Aden"))

@Composable
fun SiteHistoryScreen(viewModel: HomeViewModel, customerId: String, onBack: () -> Unit) {
    val detailsFlow = remember(viewModel, customerId) { viewModel.observeCustomerDetails(customerId) }
    val details by detailsFlow.collectAsState()
    val homeState by viewModel.state.collectAsState()
    val packageCounts = remember(homeState.packages) { homeState.packages.associate { it.pkg.id to it.quantity } }
    val orderedPackages = rememberOrderedBalances(details.packages, packageCounts)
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
                Button(enabled = !busy, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError), shape = RoundedCornerShape(10.dp), onClick = {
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
            dismissButton = { TextButton(enabled = !busy, onClick = { pending = null }) { Text("إلغاء") } },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surface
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
                OutlinedButton(enabled = !busy, shape = RoundedCornerShape(10.dp), border = najimCardBorder(), onClick = { if (packageId != null) packageId = null else onBack() }) { Text("رجوع") }
            }
        }
        if (failure != null || details.error != null || totals == null) {
            item {
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))) {
                    Text(failure ?: details.error ?: "تعذر حساب الإجماليات ضمن النطاق المسموح",
                        modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        } else if (details.loading || rows == null) {
            item { Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() } }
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
                    }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, if (visible.isNotEmpty() && !busy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant), colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("تصفية السجل") }
                }
                if (details.packages.isNotEmpty()) item(key = "history-package-grid") {
                    AdaptivePackageGrid(orderedPackages) { entry ->
                        val count = visible.count { it.packageId == entry.pkg.id }
                        PackageBalanceCard(
                            packageName = entry.pkg.name, displayValue = formatGroupedNumber(count.toLong()),
                            colorArgb = entry.pkg.colorArgb, caption = "عملية",
                            onClick = { packageId = entry.pkg.id }
                        )
                    }
                }
            } else {
                if (visible.isEmpty()) item { Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, border = najimCardBorder()) { Text("لا توجد عمليات لهذه الباقة", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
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
                        Row(Modifier.horizontalScroll(scroll).background(MaterialTheme.colorScheme.surfaceContainerLow), verticalAlignment = Alignment.CenterVertically) {
                            Text("تحديد اليوم", Modifier.width(80.dp).padding(8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            listOf("اليوم والتاريخ", "نوع العملية", "عدد الكروت", "الكروت المتبقية", "المبلغ المستحق")
                                .forEachIndexed { i, title -> HistoryCell(title, i, true) }
                        }
                    }
                    items(visible, key = { it.operation + ":" + it.rowId }) { row ->
                        Row(Modifier.horizontalScroll(scroll).background(MaterialTheme.colorScheme.surface), verticalAlignment = Alignment.CenterVertically) {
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
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun HistoryCounters(totals: SiteHistoryTotals) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            "مجموع الكروت المعطاة" to totals.delivered,
            "عدد الكروت المباعة" to totals.sold,
            "المبلغ المكتسب" to totals.earnedMinor
        ).forEachIndexed { index, (label, value) ->
            val highlighted = index == 2
            Surface(Modifier.weight(1f).fillMaxHeight().testTag("history-counter-$index"), shape = RoundedCornerShape(14.dp),
                color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                border = najimCardBorder()) {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
                    val foreground = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    Text(label, style = MaterialTheme.typography.labelMedium, color = foreground, textAlign = TextAlign.Center)
                    Text(formatGroupedNumber(value), style = MaterialTheme.typography.titleMedium.tabularNumbers(), fontWeight = FontWeight.Bold, color = foreground)
                }
            }
        }
    }
}

@Composable
private fun HistoryCell(text: String, index: Int, header: Boolean = false) {
    Text(westernDigits(text), modifier = Modifier.width(if (index == 0) 180.dp else 115.dp).padding(8.dp),
        style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
        color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        fontWeight = if (header) FontWeight.Bold else FontWeight.Normal)
}
