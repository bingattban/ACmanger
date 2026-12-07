package com.najimwifi.app.domain.model

/** A correction to the physical count only: no sale, delivery, or debt. */
data class ManualBalanceRequest(
    val operationId: String,
    val customerId: String,
    val packageId: String,
    val expectedBalance: Long,
    val expectedPackage: PackageSnapshot,
    val increase: Long,
    val decrease: Long,
    val confirmed: Boolean
) {
    val after: Long get() = adjustedBalance(expectedBalance, increase, decrease)
}

fun adjustedBalance(current: Long, increase: Long, decrease: Long): Long {
    require(current >= 0 && increase >= 0 && decrease >= 0)
    require((increase > 0) xor (decrease > 0)) { "أدخل الزيادة أو النقصان فقط" }
    require(decrease <= current) { "النقصان أكبر من الرصيد الحالي" }
    return Math.subtractExact(Math.addExact(current, increase), decrease)
}
