package com.najimwifi.app.ui.icon

import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.najimwifi.app.data.settings.AppearanceMode
import com.najimwifi.app.data.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The launcher icon follows the *saved* in-app appearance preference, but
 * package components are changed only after MainActivity leaves the screen.
 * Some Android launchers kill/restart tasks on alias changes even with
 * DONT_KILL_APP; never attempt those changes during a visible screen.
 */
internal object LauncherIconSwitcher {
    private const val TAG = "NajimLauncherIcon"
    private const val DAY = ".LauncherDayAlias"
    private const val NIGHT = ".LauncherNightAlias"

    private const val BACKGROUND_GRACE_MS = 800L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val visibility = LauncherIconVisibilityGate()
    // Invoked by the Activity on the main thread only.
    private var pendingChange: Job? = null

    fun onAppVisible() {
        visibility.onForeground()
        pendingChange?.cancel()
        pendingChange = null
    }

    fun onAppHidden(context: Context) {
        val appContext = context.applicationContext
        val token = visibility.onBackground()
        pendingChange?.cancel()
        pendingChange = scope.launch {
            // Let the exit animation finish; ignore a short background/foreground hop.
            delay(BACKGROUND_GRACE_MS)
            try {
                // Read the committed preference here, not a possibly stale Compose value.
                val appearance = SettingsStore(appContext).settings.first().appearance
                val systemDark = (appContext.resources.configuration.uiMode and
                    Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
                val dark = when (appearance) {
                    AppearanceMode.DARK -> true
                    AppearanceMode.LIGHT -> false
                    AppearanceMode.SYSTEM -> systemDark
                }
                if (isActive && visibility.mayUpdate(token)) {
                    sync(appContext, dark)
                }
            } catch (e: Exception) {
                // Icon cosmetics must never be allowed to interrupt accounting or login.
                Log.w(TAG, "Could not apply pending launcher icon", e)
            }
        }
    }

    /** Serialized to prevent quick theme taps from interleaving component changes. */
    @Synchronized
    private fun sync(context: Context, dark: Boolean) {
        try {
            val manager = context.packageManager
            val day = ComponentName(context.packageName, context.packageName + DAY)
            val night = ComponentName(context.packageName, context.packageName + NIGHT)

            val dayState = manager.getComponentEnabledSetting(day)
            val nightState = manager.getComponentEnabledSetting(night)
            val dayActive = dayState != PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            // Night is disabled by default in the manifest.
            val nightActive = nightState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            if (dark == nightActive && dayActive != nightActive) return

            val enable = PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            val disable = PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            val flags = PackageManager.DONT_KILL_APP
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Android 13+: atomically update both aliases (no gap with zero icons).
                manager.setComponentEnabledSettings(
                    listOf(
                        PackageManager.ComponentEnabledSetting(day, if (dark) disable else enable, flags),
                        PackageManager.ComponentEnabledSetting(night, if (dark) enable else disable, flags)
                    )
                )
            } else {
                // Android 11/12: enable the new launcher entry BEFORE disabling the old one.
                if (dark) {
                    if (!nightActive) manager.setComponentEnabledSetting(night, enable, flags)
                    if (dayActive) manager.setComponentEnabledSetting(day, disable, flags)
                } else {
                    if (!dayActive) manager.setComponentEnabledSetting(day, enable, flags)
                    if (nightActive) manager.setComponentEnabledSetting(night, disable, flags)
                }
            }
        } catch (e: RuntimeException) {
            // If a launcher/ROM refuses component switching, preserve the app's UI and data.
            Log.w(TAG, "Launcher did not accept icon change; application remains usable", e)
        }
    }
}
