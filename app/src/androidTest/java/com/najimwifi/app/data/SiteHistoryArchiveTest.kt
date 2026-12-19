package com.najimwifi.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.najimwifi.app.data.repository.SiteHistoryRepository
import com.najimwifi.app.data.repository.ManualBalanceRepository
import com.najimwifi.app.data.repository.SalesSummaryRepository
import kotlinx.coroutines.flow.first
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
        assertEquals(rows, dao.readSiteHistory(id, archived = true))

        // Exercise the actual manual posting, business-date boundary, package and type scope.
        val manual = ManualBalanceRepository(f.db)
        manual.adjust(ManualBalanceRequest("archive-plus", id, f.p200.id, 3, f.snapshot(f.p200), 2, 0, true))
        manual.adjust(ManualBalanceRequest("archive-minus", id, f.p200.id, 5, f.snapshot(f.p200), 0, 1, true))
        f.deliver(f.p500, 4, "archive-other-delivery")
        manual.adjust(ManualBalanceRequest("archive-other-plus", id, f.p500.id, 4, f.snapshot(f.p500), 1, 0, true))
        val day = java.time.LocalDate.of(2025, 3, 10)
        val interval = SalesDateRange.inclusive(day, day)
        val raw = f.db.openHelper.writableDatabase
        fun time(operation: String, at: Long) {
            raw.execSQL("UPDATE card_movements SET committedAtEpochMillis = ? WHERE operationId = ?",
                arrayOf<Any?>(at, operation))
        }
        time("archive-plus", interval.startInclusive)
        time("archive-minus", interval.endExclusive)
        time("archive-other-plus", interval.startInclusive)
        time("post-clear-delivery", interval.startInclusive)
        val filter = SiteHistoryFilter(interval, HistoryOperationType.MANUAL, f.p200.id)
        val active = dao.readSiteHistory(id)
        val selected = active.filter(filter::matches)
        assertEquals(selected, dao.observeSiteHistory(id, false, interval.startInclusive,
            interval.endExclusive, filter.operation.name, filter.packageId).first())
        assertEquals(1, selected.size)
        assertEquals("MANUAL_INCREASE", selected.single().operation)
        assertEquals(2L, selected.single().quantity)
        assertNull(selected.single().remaining)
        assertEquals(SiteHistoryTotals(), siteHistoryTotals(selected))
        val canonical = SalesSummaryRepository(f.db).observeTotals(id, SalesDateRange.ALL, false).first()
        val filteredRequest = SiteHistoryRemoval(f.p200.id, setOf(day), selected.map { it.historyKey() }.toSet(), filter)
        assertEquals(1, repo.remove(id, filteredRequest))
        assertEquals(active.filterNot { it.historyKey() in filteredRequest.expectedKeys }, dao.readSiteHistory(id))
        assertEquals(selected, dao.readSiteHistory(id, archived = true, startAt = interval.startInclusive,
            endAt = interval.endExclusive, operation = filter.operation.name, packageId = filter.packageId))
        assertEquals(4L, f.cards(f.p200))
        assertEquals(5L, f.cards(f.p500))
        assertEquals(540L, f.debt())
        assertEquals(canonical, SalesSummaryRepository(f.db).observeTotals(id, SalesDateRange.ALL, false).first())
        assertTrue(runCatching { repo.remove(id, filteredRequest) }.isFailure)
    }
}
