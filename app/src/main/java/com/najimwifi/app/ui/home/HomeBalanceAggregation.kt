package com.najimwifi.app.ui.home

import com.najimwifi.app.data.local.dao.CustomerPackageConsignmentRow

/** Aggregates already grouped consignment rows; never touches historical postings.
 * Signed subtotals are preserved until the final customer/package totals are checked.
 */
internal data class HomeBalanceTotals(
    val byCustomer: Map<String, Long>,
    val byPackage: Map<String, Long>
)

internal fun aggregateHomeBalances(rows: List<CustomerPackageConsignmentRow>): HomeBalanceTotals {
    val customers = HashMap<String, Long>()
    val packages = HashMap<String, Long>()
    for (row in rows) {
        customers[row.customerId] = Math.addExact(customers[row.customerId] ?: 0L, row.quantity)
        packages[row.packageId] = Math.addExact(packages[row.packageId] ?: 0L, row.quantity)
    }
    return HomeBalanceTotals(customers, packages)
}
