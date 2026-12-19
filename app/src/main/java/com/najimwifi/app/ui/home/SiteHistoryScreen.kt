package com.najimwifi.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import com.najimwifi.app.domain.model.*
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate
import com.najimwifi.app.ui.theme.najimCardBorder
import com.najimwifi.app.ui.theme.formatGroupedNumber
import com.najimwifi.app.ui.theme.tabularNumbers
import com.najimwifi.app.ui.theme.westernDigits

private val historyDate = DateTimeFormatter.ofPattern("EEEE yyyy/MM/dd HH:mm", Locale.forLanguageTag("ar"))
    .withZone(ZoneId.of("Asia/Aden"))

private data class HistoryProjection(val rows: List<SiteHistoryRow>, val totals: SiteHistoryTotals, val packageCounts: Map<String, Int>)

@Composable
fun SiteHistoryScreen(viewModel: HomeViewModel, customerId: String, onBack: () -> Unit) {
    val detailsFlow = remember(viewModel, customerId) { viewModel.observeCustomerDetails(customerId) }
    val details by detailsFlow.collectAsState()
    val homeState by viewModel.state.collectAsState()
    val packageCounts = remember(homeState.packages) { homeState.packages.associate { it.pkg.id to it.quantity } }
    val orderedPackages = rememberOrderedBalances(details.packages, packageCounts)
    var archived by rememberSaveable(customerId) { mutableStateOf(false) }
    var periodName by rememberSaveable(customerId) { mutableStateOf(SalesPeriod.ALL.name) }
    var typeName by rememberSaveable(customerId) { mutableStateOf(HistoryOperationType.ALL.name) }
    var firstDate by rememberSaveable(customerId) { mutableStateOf(LocalDate.now(reportingZone).toString()) }
    var lastDate by rememberSaveable(customerId) { mutableStateOf(firstDate) }
    var showFilters by remember { mutableStateOf(false) }
    var packageId by rememberSaveable(customerId) { mutableStateOf<String?>(null) }
    val today by produceState(LocalDate.now(reportingZone)) { while (true) { value = LocalDate.now(reportingZone); delay(60_000L) } }
    val period = SalesPeriod.valueOf(periodName)
    val kind = HistoryOperationType.valueOf(typeName)
    val filter = remember(period, kind, packageId, today, firstDate, lastDate) {
        SiteHistoryFilter(period.range(today, LocalDate.parse(firstDate), LocalDate.parse(lastDate)), kind, packageId)
    }
    var projection by remember(customerId, archived, filter) { mutableStateOf<HistoryProjection?>(null) }
    var failure by remember(customerId, archived, filter) { mutableStateOf<String?>(null) }
    LaunchedEffect(viewModel, customerId, archived, filter) {
        viewModel.observeSiteHistory(customerId, archived, filter)
            .map { rows -> HistoryProjection(rows, siteHistoryTotals(rows), rows.groupingBy { it.packageId }.eachCount()) }
            .flowOn(Dispatchers.Default)
            .catch { failure = "تعذر قراءة سجل العمليات أو حساب الإجماليات" }
            .collect { projection = it; failure = null }
    }
    var selectedDays by remember(customerId, archived, filter) { mutableStateOf<Set<LocalDate>>(emptySet()) }
    var pending by remember(customerId) { mutableStateOf<SiteHistoryRemoval?>(null) }
    var pendingScope by remember(customerId) { mutableStateOf("") }
    var busy by remember(customerId) { mutableStateOf(false) }
    var feedback by remember(customerId) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    LaunchedEffect(packageId, archived, filter) { listState.scrollToItem(0) }
    val back: () -> Unit = { if (!busy) { when { packageId != null -> packageId = null; archived -> archived = false; else -> onBack() } } }
    BackHandler(enabled = busy || packageId != null || archived, onBack = back)
    val selected = details.packages.firstOrNull { it.pkg.id == packageId }
    val visible = projection?.rows.orEmpty()
    // The catalog includes inactive packages, and Room foreign keys retain referenced packages.
    val packageOptions = remember(orderedPackages) {
        orderedPackages.map { it.pkg.id to it.pkg.name }
    }
    val rangeLabel = if (period == SalesPeriod.ALL) period.label else {
        val from = Instant.ofEpochMilli(filter.range.startInclusive).atZone(reportingZone).toLocalDate()
        val to = Instant.ofEpochMilli(filter.range.endExclusive - 1).atZone(reportingZone).toLocalDate()
        "${period.label}: $from — $to"
    }
    val scopeLabel = "$rangeLabel · ${kind.label} · ${packageOptions.firstOrNull { it.first == packageId }?.second ?: "جميع الباقات"}"
    val totals = projection?.totals
    val scroll = rememberScrollState()
    val selectedRows = remember(visible, selectedDays) {
        if (selectedDays.isEmpty()) emptyList() else visible.filter { it.siteDay() in selectedDays }
    }
    val context = LocalContext.current
    var exportRows by remember(customerId) { mutableStateOf<List<SiteHistoryRow>?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val captured = exportRows
        exportRows = null
        if (uri != null && captured != null) {
            busy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter(Charsets.UTF_8).use {
                            SiteHistoryCsv.write(it, captured)
                        }
                    }
                    feedback = "تم تصدير التقرير بنجاح"
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { feedback = "تعذر تصدير التقرير" }
                finally { busy = false }
            }
        } else {
            busy = false
            if (uri != null) feedback = "تعذر استكمال التصدير؛ أعد المحاولة"
        }
    }
    if (showFilters) HistoryFilterDialog(period, kind, packageId, LocalDate.parse(firstDate), LocalDate.parse(lastDate),
        packageOptions, onDismiss = { showFilters = false }, onApply = { nextPeriod, nextKind, nextPackage, from, to ->
            periodName = nextPeriod.name; typeName = nextKind.name; packageId = nextPackage
            firstDate = from.toString(); lastDate = to.toString(); showFilters = false; feedback = null
        })
    pending?.let { request ->
        AlertDialog(
            onDismissRequest = { if (!busy) pending = null },
            title = { Text(if (request.packageId == null) "تصفية السجل" else "حذف الأيام المحددة") },
            text = { Text("سيتم أرشفة ${request.expectedKeys.size} عملية من سجل العرض ضمن: $pendingScope. لن تتغير الأرصدة الحالية أو القيود المالية الأصلية.") },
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
                                feedback = "تعذر تحديث السجل؛ راجع العمليات وحددها مجددًا"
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
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp).testTag("site-history-list"),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (archived) "الأرشيف — ${details.customer?.name.orEmpty()}" else if (selected == null) "سجل عمليات ${details.customer?.name.orEmpty()}" else "سجل ${selected.pkg.name}",
                    Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(enabled = !busy, shape = RoundedCornerShape(10.dp), border = najimCardBorder(), onClick = back) { Text("رجوع") }
            }
        }
        if (failure != null || details.error != null) {
            item {
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))) {
                    Text(failure ?: details.error ?: "تعذر حساب الإجماليات ضمن النطاق المسموح",
                        modifier = Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        } else if (details.loading || totals == null) {
            item { Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() } }
        } else if (details.customer == null) {
            item { Text("الموقع غير موجود") }
        } else {
            item { HistoryCounters(totals) }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { showFilters = true }, enabled = !busy, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("الفلاتر") }
                    OutlinedButton(onClick = { archived = !archived; feedback = null }, enabled = !busy, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text(if (archived) "السجل النشط" else "الأرشيف") }
                    OutlinedButton(onClick = {
                        exportRows = visible
                        busy = true
                        try { export.launch("najim-site-history.csv") }
                        catch (_: Exception) { exportRows = null; busy = false; feedback = "تعذر فتح منتقي الملفات" }
                    }, enabled = !busy && visible.isNotEmpty(), modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("تصدير التقرير") }
                }
                Text(scopeLabel, style = MaterialTheme.typography.bodySmall)
                if (archived) Text("عرض فقط", style = MaterialTheme.typography.labelMedium)
            }
            feedback?.let { message ->
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(message, Modifier.weight(1f))
                        TextButton(onClick = { feedback = null }) { Text("إغلاق") }
                    }
                }
            }
            if (packageId == null) {
                if (!archived) item {
                    OutlinedButton(enabled = visible.isNotEmpty() && !busy, onClick = {
                        pendingScope = scopeLabel
                        pending = SiteHistoryRemoval(null, emptySet(), visible.map { it.historyKey() }.toSet(), filter)
                    }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, if (visible.isNotEmpty() && !busy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant), colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("تصفية السجل") }
                }
                if (details.packages.isNotEmpty()) item(key = "history-package-grid") {
                    AdaptivePackageGrid(orderedPackages) { entry ->
                        val count = projection?.packageCounts?.get(entry.pkg.id) ?: 0
                        PackageBalanceCard(
                            packageName = entry.pkg.name, displayValue = formatGroupedNumber(count.toLong()),
                            colorArgb = entry.pkg.colorArgb, caption = "عملية",
                            onClick = { if (!busy) packageId = entry.pkg.id }
                        )
                    }
                }
            }
            run {
                if (visible.isEmpty()) item { Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, border = najimCardBorder()) { Text(if (packageId != null) "لا توجد عمليات لهذه الباقة" else if (archived) "لا توجد عمليات مؤرشفة" else "لا توجد عمليات ضمن الفلاتر", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                else {
                    if (!archived && packageId != null) item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("الأيام المحددة: ${selectedDays.size}", Modifier.weight(1f))
                            TextButton(enabled = selectedRows.isNotEmpty() && !busy, onClick = {
                                val id = packageId ?: return@TextButton
                                pendingScope = "$scopeLabel · الأيام المحددة: ${selectedDays.size}"
                                pending = SiteHistoryRemoval(id, selectedDays, selectedRows.map { it.historyKey() }.toSet(), filter)
                            }) { Text("حذف المحدد", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    item {
                        Row(Modifier.horizontalScroll(scroll).background(MaterialTheme.colorScheme.surfaceContainerLow), verticalAlignment = Alignment.CenterVertically) {
                            if (!archived && packageId != null) Text("تحديد اليوم", Modifier.width(80.dp).padding(8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            listOf("اليوم والتاريخ", "نوع العملية", "عدد الكروت", "الكروت المتبقية", "المبلغ المستحق", "الباقة")
                                .forEachIndexed { i, title -> HistoryCell(title, i, true) }
                        }
                    }
                    items(visible, key = { it.operation + ":" + it.rowId }) { row ->
                        Row(Modifier.horizontalScroll(scroll).background(MaterialTheme.colorScheme.surface), verticalAlignment = Alignment.CenterVertically) {
                            val day = row.siteDay()
                            if (!archived && packageId != null) Box(Modifier.width(80.dp), contentAlignment = Alignment.Center) {
                                Checkbox(
                                    checked = day in selectedDays, enabled = !busy,
                                    onCheckedChange = { checked -> selectedDays = if (checked) selectedDays + day else selectedDays - day }
                                )
                            }
                            HistoryCell(historyDate.format(Instant.ofEpochMilli(row.occurredAt)), 0)
                            HistoryCell(row.operationLabel(), 1)
                            HistoryCell(row.quantityLabel(), 2)
                            HistoryCell(row.remaining?.toString() ?: "—", 3)
                            HistoryCell(row.amountDueMinor?.toString() ?: "—", 4)
                            HistoryCell(row.packageName.ifBlank { row.packageId }, 5)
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
