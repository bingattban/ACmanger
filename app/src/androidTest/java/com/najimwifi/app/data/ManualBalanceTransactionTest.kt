package com.najimwifi.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.najimwifi.app.data.repository.ManualBalanceRepository
import com.najimwifi.app.domain.model.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ManualBalanceTransactionTest {
    private lateinit var f: AccountingTestFixture
    @Before fun setup() = runBlocking { f = AccountingTestFixture(); f.seed() }
    @After fun teardown() = f.close()

    @Test fun adjustmentIsIdempotentAndNeverChangesSalesOrDebt() = runBlocking {
        f.deliver(f.p200, 10, "manual-test-delivery")
        val id = f.customer.id
        val dao = f.db.cardMovementDao()
        val history = dao.readSiteHistory(id)
        val debt = f.db.financialDao().currentDebt(id)
        val repo = ManualBalanceRepository(f.db)
        val plus = ManualBalanceRequest("manual-plus", id, f.p200.id, 10, f.snapshot(f.p200), 5, 0, true)
        repo.adjust(plus)
        repo.adjust(plus)
        assertEquals(15L, f.cards(f.p200))
        val minus = plus.copy(operationId = "manual-minus", expectedBalance = 15, increase = 0, decrease = 4)
        repo.adjust(minus)
        assertEquals(11L, f.cards(f.p200))
        val updated = dao.readSiteHistory(id)
        assertEquals(history, updated.filter { it.operation == "DELIVERY" })
        assertEquals(siteHistoryTotals(history), siteHistoryTotals(updated))
        assertEquals(5L, updated.single { it.operation == "MANUAL_INCREASE" }.quantity)
        assertEquals(-4L, updated.single { it.operation == "MANUAL_DECREASE" }.quantity)
        assertEquals(debt, f.db.financialDao().currentDebt(id))
        assertTrue(runCatching { repo.adjust(minus.copy(operationId = "stale")) }.isFailure)
        assertTrue(runCatching { repo.adjust(minus.copy(operationId = "negative", expectedBalance = 11, decrease = 12)) }.isFailure)
        assertEquals(11L, f.cards(f.p200))
    }
}
