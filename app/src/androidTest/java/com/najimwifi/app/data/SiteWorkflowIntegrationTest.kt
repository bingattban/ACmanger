package com.najimwifi.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.najimwifi.app.backup.RestoreValidator
import com.najimwifi.app.data.local.entity.CustomerEntity
import com.najimwifi.app.data.repository.ManualBalanceRepository
import com.najimwifi.app.data.repository.SiteHistoryRepository
import com.najimwifi.app.domain.contract.DeliveryRequest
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

        val historyBefore = f.db.cardMovementDao().readSiteHistory(customerId)
        assertTrue(settlements.hasLaterPhysicalCount(customerId, packageId,
            source.committedAtEpochMillis, source.id))
        val reversal = runCatching {
            f.repo.reverseSettlement(SettlementReversalRequest(
                "same-time-reversal", source.id, "اختبار حماية المحاسبة", "test-owner", true))
        }
        assertTrue(reversal.exceptionOrNull() is IllegalArgumentException)
        assertEquals(8L, f.cards(f.p200))
        assertEquals(source.endingDebtMinor, f.debt())
        assertEquals(historyBefore, f.db.cardMovementDao().readSiteHistory(customerId))
        assertTrue(f.db.cardMovementDao().findByOperation("same-time-reversal").isEmpty())
        assertTrue(f.db.financialDao().findByOperation("same-time-reversal").isEmpty())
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
        assertEquals(2, archive.remove(id, SiteHistoryRemoval(f.p200.id,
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
