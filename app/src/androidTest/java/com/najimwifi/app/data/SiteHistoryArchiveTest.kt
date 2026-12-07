package com.najimwifi.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.najimwifi.app.data.repository.SiteHistoryRepository
import com.najimwifi.app.domain.contract.SettlementCountInput
import com.najimwifi.app.domain.contract.SettlementRequest
import com.najimwifi.app.domain.model.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SiteHistoryArchiveTest {
    private lateinit var f: AccountingTestFixture
    @Before fun setup() = runBlocking { f = AccountingTestFixture(); f.seed() }
    @After fun teardown() = f.close()

    @Test fun clearHistoryPreservesStockDebtAndFutureOperations() = runBlocking {
        f.deliver(f.p200, 4, "archive-delivery")
        f.repo.settle(SettlementRequest(
            "archive-settlement", f.customer.id, SettlementMode.ONE, f.p200.id,
            listOf(SettlementCountInput(f.p200.id, 4, 1, f.snapshot(f.p200))),
            0, 0, confirmed = true
        ))
        val dao = f.db.cardMovementDao()
        val id = f.customer.id
        val rows = dao.readSiteHistory(id)
        assertEquals(SiteHistoryTotals(4, 3, 540), siteHistoryTotals(rows))
        val request = SiteHistoryRemoval(null, emptySet(), rows.map { it.historyKey() }.toSet())
        val repo = SiteHistoryRepository(f.db)
        assertEquals(2, repo.remove(id, request))
        assertEquals(SiteHistoryTotals(), siteHistoryTotals(dao.readSiteHistory(id)))
        assertEquals(1L, f.cards(f.p200))
        assertEquals(540L, f.db.financialDao().currentDebt(id))
        assertTrue(runCatching { repo.remove(id, request) }.isFailure)
        f.deliver(f.p200, 2, "post-clear-delivery")
        assertEquals(SiteHistoryTotals(2, 0, 0), siteHistoryTotals(dao.readSiteHistory(id)))
        assertEquals(3L, f.cards(f.p200))
    }
}
