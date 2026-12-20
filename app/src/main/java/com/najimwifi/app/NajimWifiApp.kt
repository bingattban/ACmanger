package com.najimwifi.app

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowInsetsControllerCompat
import com.najimwifi.app.data.settings.AppearanceMode
import com.najimwifi.app.data.settings.SettingsStore
import com.najimwifi.app.ui.navigation.RootNavGraph
import com.najimwifi.app.ui.settings.LocalPackageOrder
import com.najimwifi.app.ui.settings.DriveConnectionSession
import com.najimwifi.app.ui.settings.LocalDriveConnectionSession
import com.najimwifi.app.backup.DriveAuthorization
import com.najimwifi.app.backup.DriveBackupClient
import com.najimwifi.app.ui.theme.NajimWifiTheme

@Composable
fun NajimWifiApp() {
    val hostActivity = LocalActivity.current
    val context = LocalContext.current.applicationContext
    val settingsStore = remember(context) { SettingsStore(context) }
    val preferences by settingsStore.settings.collectAsState(initial = null)
    val driveAuthorization = remember(context) { DriveAuthorization(context) }
    val driveSession = remember(context) { DriveConnectionSession(driveAuthorization.selectedAccount()) }
    val driveScope = rememberCoroutineScope()
    DisposableEffect(hostActivity, driveSession) {
        val lifecycle = (hostActivity as? LifecycleOwner)?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                driveScope.launch {
                    driveSession.connectSilently(
                        authorize = driveAuthorization::tokenWithoutUi,
                        verify = DriveBackupClient(context)::verifyAccess,
                        refresh = true,
                        authorizationFailure = driveAuthorization::silentFailureMessage
                    )
                }
            }
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalDriveConnectionSession provides driveSession
    ) {
        val currentAppearance = preferences?.appearance ?: AppearanceMode.SYSTEM
        NajimWifiTheme(appearance = currentAppearance) {
            val dark = when (currentAppearance) {
                AppearanceMode.DARK -> true
                AppearanceMode.LIGHT -> false
                AppearanceMode.SYSTEM -> isSystemInDarkTheme()
            }
            // Theme changes only update Compose. Updating a launcher alias while
            // this Activity is visible can make some launchers close the task.
            // MainActivity defers the icon change until the app leaves the screen.
            SideEffect {
                hostActivity?.let { activity ->
                    val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
                    controller.isAppearanceLightStatusBars = !dark
                    controller.isAppearanceLightNavigationBars = !dark
                }
            }
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                // Wait for preferences to load: no onboarding flash or duplicate datastore collectors.
                AppSafeContent {
                    preferences?.let {
                        CompositionLocalProvider(LocalPackageOrder provides it.packageOrder) {
                            RootNavGraph(settings = it, settingsStore = settingsStore)
                        }
                    }
                }
            }
        }
    }
}

/** Keep the background edge-to-edge, but reserve the live system-bar and cutout
 * insets once for all destinations, including locked and onboarding screens.
 * safeDrawing also protects content when the IME reduces available space.
 */
@Composable
internal fun AppSafeContent(
    modifier: Modifier = Modifier,
    insets: WindowInsets = WindowInsets.safeDrawing,
    content: @Composable () -> Unit
) {
    Box(modifier.fillMaxSize().windowInsetsPadding(insets)) { content() }
}
