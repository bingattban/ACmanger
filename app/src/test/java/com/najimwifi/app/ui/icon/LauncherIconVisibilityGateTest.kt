package com.najimwifi.app.ui.icon

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherIconVisibilityGateTest {
    @Test fun neverChangesWhileAppIsVisible() {
        val gate = LauncherIconVisibilityGate()
        assertFalse(gate.mayUpdate(0L))
        val token = gate.onBackground()
        gate.onForeground()
        assertFalse(gate.mayUpdate(token))
    }

    @Test fun allowsChangeAfterAppGoesToBackground() {
        val gate = LauncherIconVisibilityGate()
        val token = gate.onBackground()
        assertTrue(gate.mayUpdate(token))
    }

    @Test fun rejectsStaleUpdateFromAnEarlierExit() {
        val gate = LauncherIconVisibilityGate()
        val first = gate.onBackground()
        gate.onForeground()
        val second = gate.onBackground()
        assertFalse(gate.mayUpdate(first))
        assertTrue(gate.mayUpdate(second))
    }

    @Test fun rejectsRepeatObsoleteBackgroundRequest() {
        val gate = LauncherIconVisibilityGate()
        val first = gate.onBackground()
        val second = gate.onBackground()
        assertFalse(gate.mayUpdate(first))
        assertTrue(gate.mayUpdate(second))
    }
}
