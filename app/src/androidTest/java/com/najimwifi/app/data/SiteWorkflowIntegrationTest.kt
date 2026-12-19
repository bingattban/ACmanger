package com.najimwifi.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.najimwifi.app.backup.RestoreValidator
import com.najimwifi.app.data.local.entity.CustomerEntity
import com.najimwifi.app.data.repository.ManualBalanceRepository
import com.najimwifi.app.data.repository.SiteHistoryRepository
import com.najimwifi.app.data.repository.SalesSummaryRepository
import kotlinx.coroutines.flow.first
import com.najimwifi.app.domain.contract.DeliveryRequest
import com.najimwifi.app.domain.contract.QuantityCorrectionRequest
import com.najimwifi.app.domain.contract.SettlementCountInput
import com.najimwifi.app.domain.contract.SettlementRequest
import com.najimwifi.app.domain.contract.SettlementReversalRequest
import com.najimwifi.app.domain.model.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Cross-feature acceptance on an isolated Room database. Never opens owner data. */
@RunWith(AndroidJUnit4::class)
class SiteWorkflowIntegrationTest {
    private lateinit var f: AccountingTestFixture
    @Before fun setup() = runBlocking { f = AccountingTestFixture(); f.seed() }
    @After fun teardown() = f.close()

    @Test fun equalTimestampPhysicalCountBlocksEarlierSettlementReversal() = runBlocking {
        val customerId = f.customer.id
        val packageId = f.p200.id
        f.deliver(f.p200, 10, "same-time-delivery")
        f.repo.settle(SettlementRequest("same-time-first-count", customerId,
            SettlementMode.ONE, packageId,
            listOf(SettlementCountInput(packageId, 10, 8, f.snapshot(f.p200))),
            0, 0, confirmed = true))

        val settlements = f.db.settlementDao()
        val source = requireNotNull(settlements.findGroupByOperation("same-time-first-count"))
        val line = settlements.findLines(source.id).single()
        assertFalse(settlements.hasLaterPhysicalCount(customerId, packageId,
            source.committedAtEpochMillis, source.id))

        // Reproduce a second committed physical count at the very same millisecond.
        // Its ID sorts before the first UUID, even though it was inserted afterwards.
        val laterId = "!same-time-second-group"
        assertTrue(laterId < source.id)
        settlements.insertGroup(source.copy(
            id = laterId, operationId = "same-time-second-count",
            previousDebtMinor = source.endingDebtMinor, totalAmountDueMinor = 0,
            singlePaymentMinor = 0, endingDebtMinor = source.endingDebtMinor,
            paymentEntryId = null))
        settlements.insertLines(listOf(line.copy(
            id = "same-time-second-line", settlementGroupId = laterId,
            stockBefore = line.stockRemaining, stockRemaining = line.stockRemaining,
            soldQuantity = 0, amountDueMinor = 0)))

        // Enough stock now exists to reverse the original delivery; it must still be blocked
        // because the posted physical count relied on that delivery.
        f.deliver(f.p200, 10, "same-time-later-delivery")
        val originalDelivery = f.db.cardMovementDao().findByOperation("same-time-delivery").single()
        val blockedDelivery = runCatching {
            f.repo.reverseQuantity(QuantityCorrectionRequest(
                operationId = "blocked-delivery-correction", originalMovementId = originalDelivery.id,
                reason = "test", authorizedBy = "test-owner", confirmed = true))
        }
        assertTrue(blockedDelivery.exceptionOrNull() is IllegalArgumentException)
        assertTrue(f.db.cardMovementDao().findByOperation("blocked-delivery-correction").isEmpty())
        val historyBefore = f.db.cardMovementDao().readSiteHistory(customerId)
        assertTrue(settlements.hasLaterPhysicalCount(customerId, packageId,
            source.committedAtEpochMillis, source.id))
        val reversal = runCatching {
            f.repo.reverseSettlement(SettlementReversalRequest(
                "same-time-reversal", source.id, "اختبار حماية المحاسبة", "test-owner", true))
        }
        assertTrue(reversal.exceptionOrNull() is IllegalArgumentException)
        assertEquals(18L, f.cards(f.p200))
        assertEquals(source.endingDebtMinor, f.debt())
        assertEquals(historyBefore, f.db.cardMovementDao().readSiteHistory(customerId))
        assertTrue(f.db.cardMovementDao().findByOperation("same-time-reversal").isEmpty())
        assertTrue(f.db.financialDao().findByOperation("same-time-reversal").isEmpty())
    }

    @Test fun salesSummaryPeriodsResetsAndCanonicalLedgerStayIndependent() = runBlocking {
        val a = f.customer.id
        val b = CustomerEntity("sales-customer-b", "محل ب", "تريم", createdAtEpochMillis = 1)
        f.db.customerDao().insert(b)
        val reporting = SalesSummaryRepository(f.db)
        val dao = f.db.cardMovementDao()
        suspend fun read(id: String? = null, range: SalesDateRange = SalesDateRange.ALL, reset: Boolean = true) =
            reporting.observeTotals(id, range, reset).first()
        suspend fun settleOne(id: String, pkg: com.najimwifi.app.data.local.entity.PackageEntity,
                              before: Long, remaining: Long, operation: String) =
            f.repo.settle(SettlementRequest(operation, id, SettlementMode.ONE, pkg.id,
                listOf(SettlementCountInput(pkg.id, before, remaining, f.snapshot(pkg))),
                f.db.financialDao().currentDebt(id), 0, confirmed = true))
        f.deliver(f.p200, 10, "summary-delivery-a1")
        f.deliver(f.p500, 6, "summary-delivery-a2")
        f.repo.settle(SettlementRequest("summary-sale-a", a, SettlementMode.ALL, null,
            listOf(SettlementCountInput(f.p200.id, 10, 8, f.snapshot(f.p200)),
                SettlementCountInput(f.p500.id, 6, 4, f.snapshot(f.p500))),
            0, 0, confirmed = true))
        f.repo.deliver(DeliveryRequest("summary-delivery-b1", b.id, f.p200.id, 10, 0, f.snapshot(f.p200), true))
        settleOne(b.id, f.p200, 10, 7, "summary-sale-b")
        f.repo.deliver(DeliveryRequest("summary-delivery-b2", b.id, f.p500.id, 4, 0, f.snapshot(f.p500), true))
        settleOne(b.id, f.p500, 4, 3, "summary-reversed")
        val reversed = requireNotNull(f.db.settlementDao().findGroupByOperation("summary-reversed"))
        f.repo.reverseSettlement(SettlementReversalRequest("summary-reversal", reversed.id,
            "اختبار ملخص المبيعات", "test-owner", true))
        f.db.customerDao().update(b.copy(isActive = false))

        // Make two historical days deterministic without changing production clocks.
        val dayA = java.time.LocalDate.of(2025, 1, 5)
        val dayB = dayA.plusDays(1)
        val timeA = SalesDateRange.inclusive(dayA, dayA).startInclusive
        val timeB = SalesDateRange.inclusive(dayB, dayB).startInclusive
        fun time(operation: String, timestamp: Long) {
            val raw = f.db.openHelper.writableDatabase
            for (table in listOf("settlement_groups", "card_movements", "financial_entries")) {
                raw.execSQL("UPDATE $table SET committedAtEpochMillis = ? WHERE operationId = ?",
                    arrayOf<Any?>(timestamp, operation))
            }
        }
        time("summary-sale-a", timeA)
        time("summary-sale-b", timeB)
        val before = read()
        assertEquals(SalesSummaryTotals(23, 7, 1800, 2), before)
        assertEquals(SalesSummaryTotals(12, 4, 1260, 1), read(a))
        assertEquals(SalesSummaryTotals(11, 3, 540, 1), read(b.id))
        assertEquals(before.copy(soldCards = 4, accountedMinor = 1260), read(range = SalesDateRange.inclusive(dayA, dayA)))
        assertEquals(before.copy(soldCards = 3, accountedMinor = 540), read(range = SalesPeriod.WEEK.range(dayB)))
        assertEquals(before, read(range = SalesDateRange.inclusive(dayA, dayB)))
        assertTrue(runCatching { SalesDateRange.inclusive(dayB, dayA) }.isFailure)

        // Use this same ledger fixture for the historical reports (not another ledger).
        val jan = SalesPeriod.MONTH.range(dayA)
        suspend fun januaryReport() = reporting.observeReports(null, jan, dayB).first()
        val canonicalJanuary = januaryReport()
        assertEquals(7L, canonicalJanuary.sold)
        assertEquals(1800L, canonicalJanuary.accountedMinor)
        assertEquals(2L, canonicalJanuary.operations)
        assertEquals(23L, canonicalJanuary.currentCards)
        assertEquals(5L, canonicalJanuary.packages.first().quantity)
        assertEquals(f.initial.id, canonicalJanuary.leastSelling?.stableId)
        val archived = dao.readSiteHistory(a)
        SiteHistoryRepository(f.db).remove(a, SiteHistoryRemoval(null, emptySet(), archived.map { it.historyKey() }.toSet()))
        assertEquals(before, read())
        assertTrue(runCatching { reporting.reset(a, false) }.isFailure)
        assertEquals(before, read())
        reporting.reset(a, true)
        assertEquals(before.copy(soldCards = 3, accountedMinor = 540), read())
        assertEquals(SalesSummaryTotals(12, 0, 0, 1), read(a))
        assertEquals(before, read(reset = false))
        assertEquals(canonicalJanuary, januaryReport())

        // A genuinely new committed operation can share the old wall-clock timestamp.
        // Its stable group ID must not be excluded by the earlier reset.
        settleOne(a, f.p200, 8, 7, "summary-new-sale-a")
        time("summary-new-sale-a", timeA)
        assertEquals(SalesSummaryTotals(22, 4, 720, 2), read())
        assertEquals(SalesSummaryTotals(11, 1, 180, 1), read(a))
        assertEquals(SalesSummaryTotals(22, 1, 180, 2), read(range = SalesDateRange.inclusive(dayA, dayA)))
        val historical = read(reset = false)
        assertEquals(SalesSummaryTotals(22, 8, 1980, 2), historical)
        reporting.reset(null, true)
        assertEquals(SalesSummaryTotals(22, 0, 0, 2), read())
        assertEquals(historical, read(reset = false))
        assertEquals(7L, f.cards(f.p200))
        assertEquals(1440L, f.debt())
        assertEquals(1L, siteHistoryTotals(dao.readSiteHistory(a)).sold)
        assertEquals(0L, read(b.id).soldCards)
        // A sale after the global reset contributes independently of the inactive customer's earlier history.
        f.db.customerDao().update(b.copy(isActive = true))
        settleOne(b.id, f.p200, 7, 6, "summary-new-sale-b")
        val march = java.time.LocalDate.of(2025, 3, 1)
        time("summary-new-sale-b", SalesDateRange.inclusive(march, march).startInclusive)
        assertEquals(SalesSummaryTotals(21, 1, 180, 2), read())

        // The local midnight boundary puts the final sale into March (February UTC).
        // A package created after the selected period is not eligible for the least-selling view.
        f.db.packageDao().insert(f.initial.copy(id = "future-package", name = "باقة لاحقة",
            normalizedName = "future-package", nominalValueMinor = 901, colorArgb = 0x778899,
            createdAtEpochMillis = SalesDateRange.inclusive(march.plusMonths(1), march.plusMonths(1)).startInclusive,
            updatedAtEpochMillis = SalesDateRange.inclusive(march.plusMonths(1), march.plusMonths(1)).startInclusive))
        val range = SalesDateRange.inclusive(dayA, march)
        val reportDay = march.plusDays(9)
        val report = reporting.observeReports(null, range, reportDay).first()
        assertEquals(listOf(8L, 0L, 1L), report.chartMonths.map { it.sold })
        assertEquals(listOf(1980L, 0L, 180L), report.months.map { it.amount })
        assertEquals(listOf(3L, 0L, 1L), report.months.map { it.operations })
        assertEquals(listOf("2025-01", "2025-02", "2025-03"), report.months.map { it.month.toString() })
        assertTrue(report.months.first().partial && report.months.last().partial && report.months.last().current)
        assertEquals(dayA, report.months.first().firstDate)
        assertEquals(march, report.months.last().lastDate)
        assertEquals(9L, report.sold)
        assertEquals(2160L, report.accountedMinor)
        assertEquals(4L, report.operations)
        assertEquals(21L, report.currentCards)
        assertEquals(listOf(7L, 2L, 0L), report.packages.map { it.quantity })
        assertEquals(f.p200.id, report.packages.first().stableId)
        assertEquals(f.initial.id, report.leastSelling?.stableId)
        assertTrue(kotlin.math.abs(requireNotNull(report.share(report.packages.first())) - 700.0 / 9.0) < 0.0001)
        assertEquals(listOf(5L, 4L), report.customers.map { it.quantity })
        assertEquals(listOf(1440L, 720L), report.customers.map { it.accountedMinor })
        val individual = reporting.observeReports(a, range, reportDay).first()
        assertEquals(listOf(a), individual.customers.map { it.stableId })
        assertEquals(5L, individual.sold)
        assertEquals(2L, individual.operations)
        assertEquals(11L, individual.currentCards)
        assertEquals(listOf(5L, 0L, 0L), individual.months.map { it.sold })
        val empty = reporting.observeReports(null, SalesPeriod.MONTH.range(march.minusMonths(1)), reportDay).first()
        assertEquals(0L, empty.sold)
        assertEquals(0L, empty.operations)
        assertEquals(21L, empty.currentCards)
        assertEquals(null, empty.share(empty.packages.first()))
        val all = reporting.observeReports(null, SalesDateRange.ALL, reportDay).first()
        assertEquals(7, all.chartMonths.size)
        assertEquals("2024-09", all.chartMonths.first().month.toString())
        assertEquals("2025-03", all.chartMonths.last().month.toString())
        assertEquals(report.sold, all.sold)
        assertEquals(report.accountedMinor, all.accountedMinor)
        val raw = f.db.openHelper.readableDatabase
        RestoreValidator().verifyLedgerQueries { sql -> raw.query(sql).use { it.moveToFirst() } }
    }

    @Test fun adjustmentSettlementScopedDeletionAndClearRemainConsistent() = runBlocking {
        val id = f.customer.id
        val other = CustomerEntity("customer-b", "محل ب", "تريم", createdAtEpochMillis = 1)
        f.db.customerDao().insert(other)
        val dao = f.db.cardMovementDao()
        val manual = ManualBalanceRepository(f.db)
        val archive = SiteHistoryRepository(f.db)

        f.deliver(f.p200, 10, "flow-delivery-a")
        f.deliver(f.p500, 6, "flow-delivery-b")
        f.repo.deliver(DeliveryRequest("flow-other", other.id, f.p200.id, 3, 0, f.snapshot(f.p200), true))
        manual.adjust(ManualBalanceRequest("flow-plus", id, f.p200.id, 10, f.snapshot(f.p200), 5, 0, true))
        assertEquals(SiteHistoryTotals(16, 0, 0), siteHistoryTotals(dao.readSiteHistory(id)))

        f.repo.settle(SettlementRequest("flow-settle", id, SettlementMode.ALL, null,
            listOf(SettlementCountInput(f.p200.id, 15, 11, f.snapshot(f.p200)),
                SettlementCountInput(f.p500.id, 6, 4, f.snapshot(f.p500))), 0, 0, confirmed = true))
        val before = dao.readSiteHistory(id)
        assertEquals(SiteHistoryTotals(16, 6, 1620), siteHistoryTotals(before))
        val first = before.filter { it.packageId == f.p200.id }
        assertEquals(SiteHistoryTotals(10, 4, 720), siteHistoryTotals(first))
        assertEquals(11L, first.single { it.operation == "SETTLEMENT" }.remaining)
        assertEquals(3, archive.remove(id, SiteHistoryRemoval(f.p200.id,
            first.map { it.siteDay() }.toSet(), first.map { it.historyKey() }.toSet())))
        assertEquals(SiteHistoryTotals(6, 2, 900), siteHistoryTotals(dao.readSiteHistory(id)))
        assertEquals(11L, f.cards(f.p200))
        assertEquals(4L, f.cards(f.p500))
        assertEquals(1620L, f.debt())
        assertEquals(SiteHistoryTotals(3, 0, 0), siteHistoryTotals(dao.readSiteHistory(other.id)))

        val stale = SiteHistoryRemoval(null, emptySet(), dao.readSiteHistory(id).map { it.historyKey() }.toSet())
        f.deliver(f.p500, 2, "flow-after-selection")
        assertTrue(runCatching { archive.remove(id, stale) }.isFailure)
        assertEquals(SiteHistoryTotals(8, 2, 900), siteHistoryTotals(dao.readSiteHistory(id)))
        assertEquals(3, archive.remove(id, SiteHistoryRemoval(null, emptySet(),
            dao.readSiteHistory(id).map { it.historyKey() }.toSet())))
        assertEquals(SiteHistoryTotals(), siteHistoryTotals(dao.readSiteHistory(id)))
        assertEquals(6L, f.cards(f.p500))

        manual.adjust(ManualBalanceRequest("flow-minus", id, f.p200.id, 11, f.snapshot(f.p200), 0, 2, true))
        f.repo.settle(SettlementRequest("flow-new-settle", id, SettlementMode.ONE, f.p200.id,
            listOf(SettlementCountInput(f.p200.id, 9, 8, f.snapshot(f.p200))), 1620, 0, confirmed = true))
        assertEquals(SiteHistoryTotals(0, 1, 180), siteHistoryTotals(dao.readSiteHistory(id)))
        assertEquals(8L, f.cards(f.p200))
        assertEquals(1800L, f.debt())
        assertEquals(3L, dao.currentBalance(other.id, f.p200.id))

        // The same validator used during backup export and restore must accept
        // the final ledger, manual adjustments and archived display memberships.
        val raw = f.db.openHelper.readableDatabase
        RestoreValidator().verifyLedgerQueries { sql -> raw.query(sql).use { it.moveToFirst() } }
        assertTrue(raw.query("PRAGMA foreign_key_check").use { !it.moveToFirst() })
    }
}
