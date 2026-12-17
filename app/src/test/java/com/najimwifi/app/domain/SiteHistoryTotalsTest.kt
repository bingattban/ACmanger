package com.najimwifi.app.domain

import com.najimwifi.app.domain.model.SiteHistoryRow
import com.najimwifi.app.domain.model.SiteHistoryTotals
import com.najimwifi.app.domain.model.SiteHistoryCsv
import java.io.StringWriter
import java.time.Instant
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

    @Test fun historyCsvPreservesArabicQuotedTextAndNeutralizesFormula() {
        val writer = StringWriter()
        val row = SiteHistoryRow("manual", "p", Instant.parse("2026-12-06T21:00:00Z").toEpochMilli(),
            "MANUAL_DECREASE", -2, null, null, packageName = "  =1+1", customerName = "محل \"أ\", تريم")
        SiteHistoryCsv.write(writer, listOf(row))
        val csv = writer.toString()
        assertEquals("\uFEFF\"العميل\",\"الباقة\",\"نوع العملية\",\"التاريخ والوقت\",\"عدد الكروت\",\"الكروت المتبقية\",\"المبلغ المستحق\"\r\n" +
            "\"محل \"\"أ\"\", تريم\",\"'  =1+1\",\"تعديل الرصيد: نقصان\",\"2026-12-07 00:00:00\",-2,,\r\n", csv)
    }

    @Test(expected = ArithmeticException::class)
    fun overflowIsRejected() {
        siteHistoryTotals(listOf(rows[0].copy(quantity = Long.MAX_VALUE), rows[2]))
    }
}
