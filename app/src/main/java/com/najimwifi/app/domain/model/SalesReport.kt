package com.najimwifi.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** A read-only aggregate row from the canonical settlement and current balance snapshot. */
data class SalesReportRow(
    val category: String,
    val stableId: String,
    val label: String,
    val detail: String,
    val quantity: Long,
    val accountedMinor: Long,
    val operations: Long,
    val colorArgb: Int
)

data class MonthlySales(
    val month: YearMonth,
    val firstDate: LocalDate,
    val lastDate: LocalDate,
    val current: Boolean,
    val sold: Long,
    val amount: Long,
    val operations: Long
) {
    val partial: Boolean get() = firstDate != month.atDay(1) || lastDate != month.atEndOfMonth()
}

data class SalesReportData(
    val sold: Long,
    val accountedMinor: Long,
    val operations: Long,
    val currentCards: Long,
    val months: List<MonthlySales>,
    val chartMonths: List<MonthlySales>,
    val customers: List<SalesReportRow>,
    val packages: List<SalesReportRow>,
    val currentStock: List<SalesReportRow>
) {
    fun share(row: SalesReportRow): Double? =
        if (sold == 0L) null else row.quantity.toDouble() / sold.toDouble() * 100.0

    val leastSelling: SalesReportRow? get() =
        packages.minWithOrNull(compareBy<SalesReportRow> { it.quantity }.thenBy { it.stableId })

    companion object {
        fun fromRows(rows: List<SalesReportRow>, range: SalesDateRange, today: LocalDate): SalesReportData {
            val monthly = rows.filter { it.category == "MONTH" }.associateBy { YearMonth.parse(it.stableId) }
            val current = YearMonth.from(today)
            val all = range == SalesDateRange.ALL
            val first = if (all) null else Instant.ofEpochMilli(range.startInclusive).atZone(reportingZone).toLocalDate()
            val last = if (all) null else Instant.ofEpochMilli(range.endExclusive - 1).atZone(reportingZone).toLocalDate()
            fun window(start: YearMonth, end: YearMonth): List<MonthlySales> {
                val count = Math.toIntExact(ChronoUnit.MONTHS.between(start, end) + 1)
                return List(count) { index ->
                    val month = start.plusMonths(index.toLong())
                    val row = monthly[month]
                    MonthlySales(month, maxOf(month.atDay(1), first ?: month.atDay(1)),
                        minOf(month.atEndOfMonth(), last ?: month.atEndOfMonth()), month == current,
                        row?.quantity ?: 0L, row?.accountedMinor ?: 0L, row?.operations ?: 0L)
                }
            }
            val start = first?.let(YearMonth::from) ?: minOf(current, monthly.keys.minOrNull() ?: current)
            val end = last?.let(YearMonth::from) ?: maxOf(current, monthly.keys.maxOrNull() ?: current)
            val ranked = rows.filter { it.category == "PACKAGE" }
                .sortedWith(compareByDescending<SalesReportRow> { it.quantity }.thenBy { it.stableId })
            val stock = rows.filter { it.category == "STOCK" }
                .sortedWith(compareBy<SalesReportRow> { it.label }.thenBy { it.detail }.thenBy { it.stableId })
            val customerRows = rows.filter { it.category == "CUSTOMER" }
                .sortedWith(compareByDescending<SalesReportRow> { it.quantity }.thenBy { it.stableId })
            fun sum(values: Iterable<Long>) = values.fold(0L, Math::addExact)
            val months = window(start, end)
            return SalesReportData(
                sum(monthly.values.map { it.quantity }),
                sum(monthly.values.map { it.accountedMinor }),
                sum(monthly.values.map { it.operations }),
                sum(stock.map { it.quantity }),
                months, if (all) window(current.minusMonths(6), current) else months,
                customerRows, ranked, stock
            )
        }
    }
}
