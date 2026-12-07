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
    val amountDueMinor: Long?
)

data class SiteHistoryTotals(
    val delivered: Long = 0,
    val sold: Long = 0,
    val earnedMinor: Long = 0
)

/** Exact historical sale values; current package prices and stock never enter these counters. */
fun siteHistoryTotals(rows: Iterable<SiteHistoryRow>): SiteHistoryTotals =
    rows.fold(SiteHistoryTotals()) { total, row ->
        require(row.quantity >= 0)
        when (row.operation) {
            "DELIVERY" -> total.copy(delivered = Math.addExact(total.delivered, row.quantity))
            "SETTLEMENT" -> total.copy(
                sold = Math.addExact(total.sold, row.quantity),
                earnedMinor = Math.addExact(total.earnedMinor, requireNotNull(row.amountDueMinor).also { require(it >= 0) })
            )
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
    val expectedKeys: Set<String>
) {
    init {
        require(expectedKeys.isNotEmpty())
        require(if (packageId == null) days.isEmpty() else packageId.isNotBlank() && days.isNotEmpty())
    }

    fun matching(rows: List<SiteHistoryRow>): List<SiteHistoryRow> =
        rows.filter { packageId == null || (it.packageId == packageId && it.siteDay() in days) }
}
