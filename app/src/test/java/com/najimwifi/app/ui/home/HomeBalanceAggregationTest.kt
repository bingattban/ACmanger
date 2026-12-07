package com.najimwifi.app.ui.home

import com.najimwifi.app.data.local.dao.CustomerPackageConsignmentRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class HomeBalanceAggregationTest {
    @Test fun `customer and package totals match both original aggregate queries`() {
        val rows = listOf(
            CustomerPackageConsignmentRow("customer-1", "package-1", 11L),
            CustomerPackageConsignmentRow("customer-1", "package-2", 7L),
            CustomerPackageConsignmentRow("customer-2", "package-1", 4L),
            CustomerPackageConsignmentRow("customer-2", "package-2", 3L)
        )
        val totals = aggregateHomeBalances(rows)
        assertEquals(mapOf("customer-1" to 18L, "customer-2" to 7L), totals.byCustomer)
        assertEquals(mapOf("package-1" to 15L, "package-2" to 10L), totals.byPackage)
    }

    @Test fun `signed intermediate amounts do not cause false negative balances`() {
        // Historical corrective entries may balance against positive postings elsewhere.
        val totals = aggregateHomeBalances(listOf(
            CustomerPackageConsignmentRow("customer-1", "package-1", -3L),
            CustomerPackageConsignmentRow("customer-1", "package-2", 3L),
            CustomerPackageConsignmentRow("customer-2", "package-1", 6L)
        ))
        assertEquals(0L, totals.byCustomer["customer-1"])
        assertEquals(3L, totals.byPackage["package-1"])
    }

    @Test fun `overflow is rejected rather than silently changing client balances`() {
        assertThrows(ArithmeticException::class.java) {
            aggregateHomeBalances(listOf(
                CustomerPackageConsignmentRow("customer-1", "package-1", Long.MAX_VALUE),
                CustomerPackageConsignmentRow("customer-1", "package-2", 1L)
            ))
        }
    }
}
