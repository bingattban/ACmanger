package com.najimwifi.app.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

class PackageGridColumnsTest {
    @Test fun columnsNeverExceedActualSpaceOnCompactScreens() {
        fun columns(width: Int) = packageGridColumns(width, 90, 10, 488)
        assertEquals(1, columns(89))
        assertEquals(1, columns(189))
        assertEquals(2, columns(190))
        assertEquals(2, columns(289))
        assertEquals(3, columns(290))
        assertEquals(3, columns(487))
        assertEquals(4, columns(488))
        assertEquals(4, columns(1200))
    }

    @Test fun measuredPixelRoundingDoesNotClipTheLastTile() {
        assertEquals(2, packageGridColumns(724, 225, 25, 1220))
        assertEquals(3, packageGridColumns(725, 225, 25, 1220))
    }
}
