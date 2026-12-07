package com.najimwifi.app.domain

import com.najimwifi.app.domain.model.SiteHistoryRow
import com.najimwifi.app.domain.model.SiteHistoryTotals
import com.najimwifi.app.domain.model.siteHistoryTotals
import org.junit.Assert.assertEquals
import org.junit.Test

class SiteHistoryTotalsTest {
    private val rows = listOf(
        SiteHistoryRow("d1", "a", 1, "DELIVERY", 100, null, null),
        SiteHistoryRow("s1", "a", 2, "SETTLEMENT", 60, 40, 18000),
        SiteHistoryRow("d2", "b", 3, "DELIVERY", 50, null, null),
        SiteHistoryRow("s2", "b", 4, "SETTLEMENT", 10, 40, 5000),
        SiteHistoryRow("s3", "b", 5, "SETTLEMENT", 0, 40, 0)
    )

    @Test fun allPackagesAndSinglePackageUseSameHistoricalValues() {
        assertEquals(SiteHistoryTotals(150, 70, 23000), siteHistoryTotals(rows))
        assertEquals(SiteHistoryTotals(100, 60, 18000), siteHistoryTotals(rows.filter { it.packageId == "a" }))
        assertEquals(SiteHistoryTotals(), siteHistoryTotals(emptyList()))
    }

    @Test fun removingRowsFromDisplayRecalculatesCounters() {
        assertEquals(SiteHistoryTotals(150, 10, 5000), siteHistoryTotals(rows.filterNot { it.rowId == "s1" }))
    }

    @Test(expected = ArithmeticException::class)
    fun overflowIsRejected() {
        siteHistoryTotals(listOf(rows[0].copy(quantity = Long.MAX_VALUE), rows[2]))
    }
}
