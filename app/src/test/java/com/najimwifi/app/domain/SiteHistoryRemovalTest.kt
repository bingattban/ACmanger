package com.najimwifi.app.domain

import com.najimwifi.app.domain.model.*
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class SiteHistoryRemovalTest {
    private fun row(id: String, pkg: String, time: String) =
        SiteHistoryRow(id, pkg, Instant.parse(time).toEpochMilli(), "DELIVERY", 1, null, null)

    @Test fun localDaySelectionIsPackageScopedAcrossUtcMidnight() {
        val a = row("a", "p", "2026-12-06T21:00:00Z")
        val b = row("b", "p", "2026-12-07T20:59:59Z")
        val c = row("c", "q", "2026-12-07T00:00:00Z")
        val d = row("d", "p", "2026-12-07T21:00:00Z")
        val rows = listOf(a, b, c, d)
        val request = SiteHistoryRemoval("p", setOf(LocalDate.parse("2026-12-07")), setOf(a.historyKey(), b.historyKey()))
        assertEquals(listOf(a, b), request.matching(rows))
        assertEquals(rows, SiteHistoryRemoval(null, emptySet(), rows.map { it.historyKey() }.toSet()).matching(rows))
    }
}
