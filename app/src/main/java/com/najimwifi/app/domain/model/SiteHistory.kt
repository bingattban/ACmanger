package com.najimwifi.app.domain.model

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
