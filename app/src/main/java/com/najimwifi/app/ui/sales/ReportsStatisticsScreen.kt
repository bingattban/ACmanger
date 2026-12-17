package com.najimwifi.app.ui.sales

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.najimwifi.app.data.repository.SalesSummaryRepository
import com.najimwifi.app.domain.model.*
import com.najimwifi.app.ui.theme.StitchPageHeader
import com.najimwifi.app.ui.theme.formatGroupedNumber
import com.najimwifi.app.ui.theme.najimCardBorder
import java.time.Instant
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect

private enum class ReportSection(val label: String) {
    SALES("تقرير المبيعات"), CUSTOMERS("تقرير العملاء"), PACKAGES("تقرير الباقات"),
    STOCK("تقرير العهدة"), ACCOUNTING("تقرير المحاسبة"), MONTHS("مقارنة الأشهر")
}

private fun MonthlySales.monthName(): String =
    month.month.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("ar")) + " " + month.year

private fun MonthlySales.note(): String =
    listOfNotNull(if (partial) "$firstDate — $lastDate" else null, if (current) "غير مكتمل" else null).joinToString(" · ")

private fun SalesDateRange.description(): String =
    if (this == SalesDateRange.ALL) "جميع الفترات" else
        "${Instant.ofEpochMilli(startInclusive).atZone(reportingZone).toLocalDate()} — " +
            Instant.ofEpochMilli(endExclusive - 1).atZone(reportingZone).toLocalDate()

@Composable
internal fun ReportsStatisticsScreen(
    repository: SalesSummaryRepository,
    customerId: String?,
    scopeLabel: String,
    period: SalesPeriod,
    range: SalesDateRange,
    today: LocalDate,
    onBack: () -> Unit
) {
    var sectionName by rememberSaveable(customerId) { mutableStateOf(ReportSection.SALES.name) }
    val section = ReportSection.valueOf(sectionName)
    var retry by remember { mutableIntStateOf(0) }
    var report by remember(repository, customerId, range, today, retry) { mutableStateOf<SalesReportData?>(null) }
    var failed by remember(repository, customerId, range, today, retry) { mutableStateOf(false) }
    LaunchedEffect(repository, customerId, range, today, retry) {
        try { repository.observeReports(customerId, range, today).collect { report = it; failed = false } }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { report = null; failed = true }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        StitchPageHeader("التقارير والإحصائيات", onBack = onBack)
        val value = report
        when {
            failed -> {
                Text("تعذر قراءة التقارير والإحصائيات")
                Button(onClick = { retry++ }) { Text("إعادة المحاولة") }
            }
            value == null -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("sales-reports-list"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item {
                    Text(scopeLabel, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text("${period.label}: ${range.description()}", style = MaterialTheme.typography.bodyMedium)
                    Text("التقارير التاريخية لا تتأثر بتصفير عدادات الملخص",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                item {
                    Text("المبيعات الشهرية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (period == SalesPeriod.ALL) Text("آخر 7 أشهر بما فيها الشهر الجاري",
                        style = MaterialTheme.typography.bodySmall)
                    MonthlyChart(value.chartMonths)
                }
                item { ReportHeading("الباقات الأكثر مبيعًا") }
                if (value.sold == 0L) item { Text("لا توجد مبيعات خلال الفترة المحددة") }
                else items(value.packages.filter { it.quantity > 0L }, key = { "rank:" + it.stableId }) { pkg ->
                    PackageRanking(pkg, value.share(pkg) ?: 0.0)
                }
                item {
                    ReportHeading("التقارير")
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ReportSection.entries.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                pair.forEach { option ->
                                    if (option == section) Button(onClick = {}, enabled = false,
                                        modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) {
                                        Text(option.label, textAlign = TextAlign.Center)
                                    } else OutlinedButton(onClick = { sectionName = option.name },
                                        modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) {
                                        Text(option.label, textAlign = TextAlign.Center)
                                    }
                                }
                            }
                        }
                    }
                }
                item { ReportHeading(section.label) }
                when (section) {
                    ReportSection.SALES -> {
                        item { ReportLine("إجمالي المبيعات", quantity = value.sold, amount = value.accountedMinor) }
                        items(value.months) { month -> ReportLine(month.monthName(), month.note(), month.sold, month.amount) }
                    }
                    ReportSection.CUSTOMERS -> {
                        if (value.customers.isEmpty()) item { Text("لا توجد بيانات عملاء") }
                        items(value.customers, key = { "customer:" + it.stableId }) { row ->
                            ReportLine(row.label, row.detail, row.quantity, row.accountedMinor)
                        }
                    }
                    ReportSection.PACKAGES -> {
                        item {
                            Text("الأقل مبيعًا يشمل الباقات القائمة خلال الفترة حتى دون مبيعات",
                                style = MaterialTheme.typography.bodySmall)
                            val most = value.packages.firstOrNull { it.quantity > 0 }
                            val least = value.leastSelling
                            Text("الأكثر مبيعًا: " + (most?.label ?: "لا توجد مبيعات"))
                            Text("الأقل مبيعًا: " + (least?.let { "${it.label} — ${formatGroupedNumber(it.quantity)} كرت" } ?: "لا توجد باقات"))
                        }
                        items(value.packages, key = { "package:" + it.stableId }) { row ->
                            ReportLine(row.label, quantity = row.quantity, amount = row.accountedMinor)
                        }
                    }
                    ReportSection.STOCK -> {
                        item {
                            Text("العهدة الحالية — رصيد حالي مستقل عن الفترة التاريخية",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            ReportLine("إجمالي العهدة الحالية", quantity = value.currentCards, amount = null)
                        }
                        if (value.currentStock.isEmpty()) item { Text("لا توجد عهدة حالية") }
                        items(value.currentStock, key = { "stock:" + it.stableId }) { row ->
                            ReportLine(row.label, row.detail, row.quantity, null)
                        }
                    }
                    ReportSection.ACCOUNTING -> {
                        item {
                            ReportLine("إجمالي المحاسبة", quantity = value.operations, amount = value.accountedMinor, unit = "عملية")
                            Text("تحتسب المحاسبة متعددة الباقات عملية واحدة",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        items(value.months) { month ->
                            ReportLine(month.monthName(), month.note(), month.operations, month.amount, unit = "عملية")
                        }
                    }
                    ReportSection.MONTHS -> {
                        item { Text("المقارنة بالقيم الفعلية للفترات الموضحة؛ الشهر الجاري غير مكتمل",
                            style = MaterialTheme.typography.bodySmall) }
                        items(value.months) { month -> ReportLine(month.monthName(), month.note(), month.sold, month.amount) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportHeading(label: String) {
    Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun MonthlyChart(months: List<MonthlySales>) {
    val max = months.maxOfOrNull { it.sold }?.coerceAtLeast(1L) ?: 1L
    Surface(shape = RoundedCornerShape(14.dp), border = najimCardBorder(), modifier = Modifier.fillMaxWidth()) {
        // The app's RTL direction puts the oldest item at the right edge.
        LazyRow(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(months, key = { it.month.toString() }) { month ->
                Column(Modifier.width(100.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(formatGroupedNumber(month.sold), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelLarge)
                    Box(Modifier.height(112.dp).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.width(34.dp).height((110.0 * month.sold.toDouble() / max.toDouble()).toFloat().dp)
                            .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
                    }
                    HorizontalDivider()
                    Text(month.monthName(), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                    if (month.note().isNotEmpty()) Text(month.note(), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun PackageRanking(row: SalesReportRow, share: Double) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(row.label, Modifier.weight(1f))
            Text(formatGroupedNumber(row.quantity) + " · " + String.format(Locale.ROOT, "%.1f%%", share))
        }
        Box(Modifier.fillMaxWidth().height(12.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))) {
            Box(Modifier.fillMaxWidth((share / 100.0).toFloat().coerceIn(0f, 1f)).fillMaxHeight()
                .background(Color(row.colorArgb or 0xFF000000.toInt()), RoundedCornerShape(6.dp)))
        }
    }
}

@Composable
private fun ReportLine(label: String, detail: String = "", quantity: Long, amount: Long?, unit: String = "كرت") {
    Surface(shape = RoundedCornerShape(12.dp), border = najimCardBorder(), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, fontWeight = FontWeight.SemiBold)
            if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatGroupedNumber(quantity) + " " + unit, fontWeight = FontWeight.Bold)
            if (amount != null) Text("مبلغ المحاسبة: " + formatGroupedNumber(amount), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
