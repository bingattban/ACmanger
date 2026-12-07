package com.najimwifi.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.najimwifi.app.data.repository.CatalogRepositoryImpl
import com.najimwifi.app.domain.contract.RemovalResult
import com.najimwifi.app.domain.contract.SettlementCountInput
import com.najimwifi.app.domain.contract.SettlementRequest
import com.najimwifi.app.domain.model.SettlementMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OperationsAndRemovalTest {
    private lateinit var f: AccountingTestFixture

    @Before fun setup() = runBlocking { f = AccountingTestFixture(); f.seed() }
    @After fun teardown() = f.close()

    @Test fun additionAppearsImmediatelyInCustomerJournalWithoutAuditRow() = runBlocking {
        f.deliver(f.p200, 3, "test-delivery-op")
        val movements = f.db.cardMovementDao().observeJournal(f.customer.id, f.p200.id).first()
        assertTrue(movements.any { it.operationId == "test-delivery-op" && it.quantity == 3L })
        assertNull(f.db.auditDao().findById("test-delivery-op"))
    }

    @Test fun committedSettlementUpdatesCustomerJournalWithoutAuditRow() = runBlocking {
        f.deliver(f.p200, 4, "test-due-delivery")
        f.repo.settle(SettlementRequest(
            "test-due-settlement", f.customer.id, SettlementMode.ONE, f.p200.id,
            listOf(SettlementCountInput(f.p200.id, 4, 1, f.snapshot(f.p200))),
            0, 0, confirmed = true
        ))
        val group = requireNotNull(f.db.settlementDao().findGroupByOperation("test-due-settlement"))
        assertEquals(540L, group.totalAmountDueMinor)
        val lines = f.db.settlementDao().observeLinesForCustomerPackage(f.customer.id, f.p200.id).first()
        assertEquals(3L, lines.single().soldQuantity)
        assertNull(f.db.auditDao().findById("test-due-settlement"))
    }

    @Test fun customerRemovalRejectsRemainingCardsWithoutTouchingHistory() = runBlocking {
        f.deliver(f.p200, 3)
        val catalog = CatalogRepositoryImpl(f.db)
        val customer = requireNotNull(f.db.customerDao().findById(f.customer.id))
        assertTrue(runCatching {
            catalog.removeCustomer(customer.id, customer.updatedAtEpochMillis)
        }.isFailure)
        assertEquals(3L, f.cards(f.p200))
    }

    @Test fun customerDeletionAfterFullSaleLeavesNoOrphanEntries() = runBlocking {
        f.deliver(f.p200, 5)
        f.repo.settle(SettlementRequest(
            "purge-settle-c", f.customer.id, SettlementMode.ONE, f.p200.id,
            listOf(SettlementCountInput(f.p200.id, 5, 0, f.snapshot(f.p200))),
            0, 0, confirmed = true
        ))
        val catalog = CatalogRepositoryImpl(f.db)
        val customer = requireNotNull(f.db.customerDao().findById(f.customer.id))
        assertEquals(RemovalResult.DELETED, catalog.removeCustomer(
            customer.id, customer.updatedAtEpochMillis
        ))
        assertNull(f.db.customerDao().findById(customer.id))
        assertTrue(f.db.cardMovementDao().observeJournal(customer.id, f.p200.id).first().isEmpty())
    }

    @Test fun packageDeletionAfterFullSaleKeepsCustomer() = runBlocking {
        f.deliver(f.p200, 4)
        f.repo.settle(SettlementRequest(
            "purge-settle-p", f.customer.id, SettlementMode.ONE, f.p200.id,
            listOf(SettlementCountInput(f.p200.id, 4, 0, f.snapshot(f.p200))),
            0, 0, confirmed = true
        ))
        val catalog = CatalogRepositoryImpl(f.db)
        val pkg = requireNotNull(f.db.packageDao().findById(f.p200.id))
        assertEquals(RemovalResult.DELETED, catalog.removePackage(
            pkg.id, pkg.updatedAtEpochMillis
        ))
        assertNull(f.db.packageDao().findById(pkg.id))
        assertTrue(f.db.customerDao().findById(f.customer.id) != null)
        assertTrue(f.db.cardMovementDao().observeJournal(f.customer.id, pkg.id).first().isEmpty())
    }
}
