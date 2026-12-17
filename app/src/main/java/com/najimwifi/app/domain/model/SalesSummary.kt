package com.najimwifi.app.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

val reportingZone: ZoneId = ZoneId.of("Asia/Aden")

data class SalesDateRange(val startInclusive: Long, val endExclusive: Long) {
    init { require(startInclusive < endExclusive) }
    companion object {
        val ALL = SalesDateRange(0L, Long.MAX_VALUE)
        fun inclusive(first: LocalDate, last: LocalDate): SalesDateRange {
            require(!last.isBefore(first))
            return SalesDateRange(first.atStartOfDay(reportingZone).toInstant().toEpochMilli(),
                last.plusDays(1).atStartOfDay(reportingZone).toInstant().toEpochMilli())
        }
    }
}

enum class SalesPeriod(val label: String) {
    ALL("جميع الفترات"), TODAY("اليوم"), WEEK("هذا الأسبوع"), MONTH("هذا الشهر"), CUSTOM("فترة مخصصة");
    fun range(today: LocalDate, first: LocalDate = today, last: LocalDate = today): SalesDateRange = when (this) {
        ALL -> SalesDateRange.ALL
        TODAY -> SalesDateRange.inclusive(today, today)
        WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).let {
            SalesDateRange.inclusive(it, it.plusDays(6))
        }
        MONTH -> today.withDayOfMonth(1).let { SalesDateRange.inclusive(it, it.plusMonths(1).minusDays(1)) }
        CUSTOM -> SalesDateRange.inclusive(first, last)
    }
}

data class SalesSummaryTotals(val currentCards: Long, val soldCards: Long, val accountedMinor: Long, val customerCount: Long)
