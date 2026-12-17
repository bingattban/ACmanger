package com.najimwifi.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A display projection, not a new ledger or a balance mutation. */
data class SiteHistoryRow(
    val rowId: String,
    val packageId: String,
    val occurredAt: Long,
    val operation: String,
    val quantity: Long,
    val remaining: Long?,
    val amountDueMinor: Long?,
    val packageName: String = "",
    val customerName: String = "",
    val isReversed: Boolean = false
)

data class SiteHistoryTotals(
    val delivered: Long = 0,
    val sold: Long = 0,
    val earnedMinor: Long = 0
)

/** Exact historical sale values; current package prices and stock never enter these counters. */
fun siteHistoryTotals(rows: Iterable<SiteHistoryRow>): SiteHistoryTotals =
    rows.fold(SiteHistoryTotals()) { total, row ->
        if (row.isReversed) return@fold total
        require(row.quantity >= 0 || row.operation == "MANUAL_DECREASE")
        when (row.operation) {
            "DELIVERY" -> total.copy(delivered = Math.addExact(total.delivered, row.quantity))
            "SETTLEMENT" -> total.copy(
                sold = Math.addExact(total.sold, row.quantity),
                earnedMinor = Math.addExact(total.earnedMinor, requireNotNull(row.amountDueMinor).also { require(it >= 0) })
            )
            "MANUAL_INCREASE", "MANUAL_DECREASE" -> total
            else -> error("Unsupported history operation")
        }
    }

/** Days are always interpreted in the same timezone as the visible table. */
fun SiteHistoryRow.siteDay(): LocalDate =
    Instant.ofEpochMilli(occurredAt).atZone(ZoneId.of("Asia/Aden")).toLocalDate()

fun SiteHistoryRow.historyKey(): String = "$operation:$rowId"

/** null package means the entire site; otherwise only the selected package/days. */
data class SiteHistoryRemoval(
    val packageId: String?,
    val days: Set<LocalDate>,
    val expectedKeys: Set<String>,
    val filter: SiteHistoryFilter? = null
) {
    init {
        require(expectedKeys.isNotEmpty())
        require(if (packageId == null) days.isEmpty() else packageId.isNotBlank() && days.isNotEmpty())
        require(filter == null || filter.packageId == packageId)
    }

    fun matching(rows: List<SiteHistoryRow>): List<SiteHistoryRow> =
        rows.filter { (filter == null || filter.matches(it)) &&
            (packageId == null || (it.packageId == packageId && it.siteDay() in days)) }
}

enum class HistoryOperationType(val label: String) {
    ALL("جميع العمليات"), DELIVERY("إضافة الكروت"), SETTLEMENT("المحاسبة"), MANUAL("تعديل الرصيد");

    fun matches(row: SiteHistoryRow): Boolean = when (this) {
        ALL -> true
        DELIVERY -> row.operation == "DELIVERY"
        SETTLEMENT -> row.operation == "SETTLEMENT"
        MANUAL -> row.operation == "MANUAL_INCREASE" || row.operation == "MANUAL_DECREASE"
    }
}

data class SiteHistoryFilter(
    val range: SalesDateRange = SalesDateRange.ALL,
    val operation: HistoryOperationType = HistoryOperationType.ALL,
    val packageId: String? = null
) {
    fun matches(row: SiteHistoryRow): Boolean =
        (packageId == null || packageId == row.packageId) &&
        operation.matches(row) && row.occurredAt >= range.startInclusive && row.occurredAt < range.endExclusive
}

fun SiteHistoryRow.operationLabel(): String = (when (operation) {
    "DELIVERY" -> "إضافة"
    "SETTLEMENT" -> "محاسبة"
    "MANUAL_INCREASE" -> "تعديل الرصيد: زيادة"
    "MANUAL_DECREASE" -> "تعديل الرصيد: نقصان"
    else -> error("Unsupported history operation")
}) + if (isReversed) " (معكوسة)" else ""

fun SiteHistoryRow.quantityLabel(): String =
    if (operation == "MANUAL_INCREASE") "+$quantity" else quantity.toString()
