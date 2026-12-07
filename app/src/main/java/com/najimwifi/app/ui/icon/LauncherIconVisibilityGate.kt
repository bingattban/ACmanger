package com.najimwifi.app.ui.icon

/**
 * Keeps launcher-component changes out of the foreground Activity.
 * A generation token invalidates work queued for an earlier background period.
 */
internal class LauncherIconVisibilityGate {
    private var foreground = true
    private var generation = 0L

    @Synchronized
    fun onForeground() {
        foreground = true
        generation++
    }

    @Synchronized
    fun onBackground(): Long {
        foreground = false
        return ++generation
    }

    @Synchronized
    fun mayUpdate(token: Long): Boolean = !foreground && generation == token
}
