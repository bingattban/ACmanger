package com.najimwifi.app.ui.sales

import android.app.DatePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.najimwifi.app.data.repository.SalesSummaryRepository
import com.najimwifi.app.data.local.entity.CustomerEntity
import com.najimwifi.app.domain.model.*
import com.najimwifi.app.ui.theme.StitchPageHeader
import com.najimwifi.app.ui.theme.formatGroupedNumber
import com.najimwifi.app.ui.theme.najimCardBorder
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** Screen-scoped saved selection; a customer never falls back silently to global scope. */
@Composable
fun SalesSummaryRoute(repository: SalesSummaryRepository, onBack: () -> Unit) {
    var periodName by rememberSaveable { mutableStateOf(SalesPeriod.ALL.name) }
    var firstText by rememberSaveable { mutableStateOf(LocalDate.now(reportingZone).toString()) }
    var lastText by rememberSaveable { mutableStateOf(firstText) }
    var showingCustomers by rememberSaveable { mutableStateOf(false) }
    var customerId by rememberSaveable { mutableStateOf<String?>(null) }
    var resetDialog by remember { mutableStateOf(false) }
    var showingReports by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val today by produceState(LocalDate.now(reportingZone)) {
        while (true) { value = LocalDate.now(reportingZone); delay(60_000L) }
    }
    val period = SalesPeriod.valueOf(periodName)
    val first = LocalDate.parse(firstText)
    val last = LocalDate.parse(lastText)
    val range = remember(period, today, first, last) {
        if (period == SalesPeriod.CUSTOM && last.isBefore(first)) null else period.range(today, first, last)
    }
    val goBack: () -> Unit = {
        if (!busy) {
            when {
                resetDialog -> resetDialog = false
                showingReports -> showingReports = false
                customerId != null -> { customerId = null; showingCustomers = true; feedback = null }
                showingCustomers -> { showingCustomers = false; feedback = null }
                else -> onBack()
            }
        }
    }
    BackHandler(enabled = busy || resetDialog || showingReports || showingCustomers || customerId != null, onBack = goBack)
    var customers by remember(repository, retry) { mutableStateOf<List<CustomerEntity>?>(null) }
    var customersFailed by remember(repository, retry) { mutableStateOf(false) }
    LaunchedEffect(repository, retry) {
        try { repository.observeCustomers().collect { customers = it; customersFailed = false } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { customersFailed = true; customers = null }
    }
    val selected = customers?.firstOrNull { it.id == customerId }
    if (showingReports && range != null && customers != null && !customersFailed && (customerId == null || selected != null)) {
        ReportsStatisticsScreen(repository, customerId, selected?.let { "${it.name} — ${it.location}" } ?: "جميع العملاء", period, range, today, goBack)
        return
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        StitchPageHeader(if (showingCustomers && customerId == null) "العملاء" else "ملخص المبيعات", onBack = goBack)
        if (customersFailed) {
            Text("تعذر قراءة العملاء")
            Button(onClick = { retry++ }) { Text("إعادة المحاولة") }
        } else if (customers == null) {
            CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
        } else if (showingCustomers && customerId == null) {
            val rows = requireNotNull(customers)
            if (rows.isEmpty()) Text("لا توجد بيانات عملاء")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(rows, key = { it.id }) { customer ->
                    Surface(onClick = { customerId = customer.id; feedback = null },
                        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                        border = najimCardBorder()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(customer.name, style = MaterialTheme.typography.titleMedium)
                            Text(customer.location, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        } else if (customerId != null && selected == null) {
            Text("العميل غير موجود")
        } else {
            TextButton(onClick = { showingReports = true }, enabled = !busy && range != null,
                modifier = Modifier.fillMaxWidth()) {
                Text("التقارير والإحصائيات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            LazyColumn(modifier = Modifier.testTag("sales-summary-list"), verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    Text(selected?.name ?: "جميع العملاء", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    selected?.let { Text(it.location, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                item {
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        OutlinedButton(onClick = { expanded = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(period.label) }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            SalesPeriod.entries.forEach { option ->
                                DropdownMenuItem(text = { Text(option.label) }, onClick = {
                                    periodName = option.name; expanded = false; feedback = null
                                })
                            }
                        }
                    }
                }
                if (period == SalesPeriod.CUSTOM) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DateControl("من", first, !busy, { firstText = it.toString() }, Modifier.weight(1f))
                            DateControl("إلى", last, !busy, { lastText = it.toString() }, Modifier.weight(1f))
                        }
                        if (range == null) Text("تاريخ النهاية يجب ألا يسبق البداية", color = MaterialTheme.colorScheme.error)
                    }
                }
                if (range != null) {
                    item {
                        key(customerId, range, retry) {
                            var total by remember { mutableStateOf<SalesSummaryTotals?>(null) }
                            var failed by remember { mutableStateOf(false) }
                            LaunchedEffect(repository, customerId, range, retry) {
                                try { repository.observeTotals(customerId, range).collect { total = it; failed = false } }
                                catch (cancelled: CancellationException) { throw cancelled }
                                catch (_: Exception) { failed = true; total = null }
                            }
                            val value = total
                            when {
                                failed -> {
                                    Text("تعذر قراءة ملخص المبيعات")
                                    Button(onClick = { retry++ }) { Text("إعادة المحاولة") }
                                }
                                value == null -> CircularProgressIndicator()
                                else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        SummaryCard(if (selected == null) "إجمالي الكروت لدى العملاء" else "الكروت لدى العميل",
                                            value.currentCards, Modifier.weight(1f), "الرصيد الحالي")
                                        SummaryCard("الكروت المباعة", value.soldCards, Modifier.weight(1f))
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        SummaryCard("إجمالي مبلغ المحاسبة", value.accountedMinor, Modifier.weight(1f))
                                        if (selected == null) SummaryCard("عدد العملاء", value.customerCount, Modifier.weight(1f),
                                            onClick = { showingCustomers = true; feedback = null })
                                        else Spacer(Modifier.weight(1f))
                                    }
                                    OutlinedButton(onClick = { resetDialog = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                        Text("تصفير عدادات المبيعات")
                                    }
                                }
                            }
                        }
                    }
                }
                item {
                    Text("الرصيد الحالي وعدد العملاء لا يتأثران بالفترة أو التصفير. التقارير التاريخية لا تتأثر بتصفير عدادات الملخص.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    feedback?.let { Text(it) }
                }
            }
        }
    }
    if (resetDialog) {
        val target = customerId
        AlertDialog(
            onDismissRequest = { if (!busy) resetDialog = false },
            title = { Text("تصفير عدادات المبيعات") },
            text = { Text((if (target == null) "ستبدأ عدادات المبيعات لجميع العملاء من الصفر."
                else "ستبدأ عدادات المبيعات للعميل ${selected?.name.orEmpty()} فقط من الصفر.") +
                " يشمل التصفير جميع الفترات. ستبقى السجلات الأصلية والأرصدة والتقارير التاريخية محفوظة.") },
            confirmButton = {
                TextButton(enabled = !busy && (target == null || selected != null), onClick = {
                    if (!busy) {
                        busy = true
                        scope.launch {
                            try {
                                repository.reset(target, confirmed = true)
                                resetDialog = false
                                feedback = "تم تصفير عدادات المبيعات بنجاح"
                            } catch (cancelled: CancellationException) { throw cancelled }
                            catch (_: Exception) { resetDialog = false; feedback = "تعذر تصفير العدادات؛ لم تتغير البيانات" }
                            finally { busy = false }
                        }
                    }
                }) { Text(if (busy) "جارٍ التصفير…" else "تأكيد") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { resetDialog = false }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun DateControl(label: String, value: LocalDate, enabled: Boolean, onChange: (LocalDate) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    OutlinedButton(modifier = modifier, enabled = enabled, onClick = {
        DatePickerDialog(context, { _, year, month, day ->
            onChange(LocalDate.of(year, month + 1, day))
        }, value.year, value.monthValue - 1, value.dayOfMonth).show()
    }) { Text("$label: $value", textAlign = TextAlign.Center) }
}

@Composable
private fun SummaryCard(label: String, value: Long, modifier: Modifier, subtitle: String? = null, onClick: (() -> Unit)? = null) {
    Surface(modifier = modifier.height(128.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(14.dp), border = najimCardBorder(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
            Text(formatGroupedNumber(value), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            subtitle?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
        }
    }
}
