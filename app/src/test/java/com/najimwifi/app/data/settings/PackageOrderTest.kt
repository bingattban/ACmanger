package com.najimwifi.app.data.settings

import com.najimwifi.app.domain.model.Package
import org.junit.Assert.assertEquals
import org.junit.Test

class PackageOrderTest {
    private val a = Package("a", "ألف", 500, 100, 0, createdAtEpochMillis = 20)
    private val b = Package("b", "باء", 100, 100, 0, createdAtEpochMillis = 30)
    private val c = Package("c", "ياء", 300, 100, 0, isActive = false, createdAtEpochMillis = 10)
    private val source = listOf(a, b, c)
    private val counts = mapOf("a" to 30L, "b" to 10L, "c" to 20L)

    @Test fun allFourCriteriaSupportBothDirections() {
        val ascending = mapOf(
            PackageSortKey.VALUE to listOf("b", "c", "a"),
            PackageSortKey.ADDED_DATE to listOf("c", "a", "b"),
            PackageSortKey.NAME to listOf("a", "b", "c"),
            PackageSortKey.CARD_COUNT to listOf("b", "c", "a")
        )
        ascending.forEach { (key, expected) ->
            assertEquals(expected, sortPackages(source, PackageOrder(key, true), counts) { it }.map { it.id })
            assertEquals(expected.reversed(), sortPackages(source, PackageOrder(key, false), counts) { it }.map { it.id })
        }
        assertEquals(listOf(a, b, c), source)
    }

    @Test fun equalAndMissingCountsUseStableIdAndLiveCountsReorder() {
        val order = PackageOrder(PackageSortKey.CARD_COUNT, false)
        assertEquals(listOf("a", "b", "c"), sortPackages(source.reversed(), order, emptyMap()) { it }.map { it.id })
        assertEquals(listOf("c", "a", "b"), sortPackages(source, order, mapOf("c" to Long.MAX_VALUE)) { it }.map { it.id })
    }
}
