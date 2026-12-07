package com.najimwifi.app.ui.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.view.WindowManager
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.najimwifi.app.data.di.AppContainer
import com.najimwifi.app.diagnostics.NajimDiagnostics
import com.najimwifi.app.data.settings.NajimSettings
import com.najimwifi.app.data.settings.SettingsStore
import com.najimwifi.app.domain.service.DebtAlertOptions
import com.najimwifi.app.security.LoginSessionManager
import com.najimwifi.app.ui.alerts.LocalAlertCoordinator
import com.najimwifi.app.ui.home.SiteHistoryScreen
import com.najimwifi.app.ui.home.CustomerDetailsScreen
import com.najimwifi.app.ui.home.HomeScreen
import com.najimwifi.app.ui.home.HomeViewModel
import com.najimwifi.app.ui.home.PackageLedgerScreen
import com.najimwifi.app.ui.management.ManagementViewModel
import com.najimwifi.app.ui.security.LoginScreen
import com.najimwifi.app.ui.security.SecurityViewModel
import com.najimwifi.app.ui.settings.SettingsScreen
import com.najimwifi.app.ui.welcome.WelcomeScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HOME_CUSTOMER_ROUTE = "home/customer/{customerId}"
private const val HOME_SITE_HISTORY_ROUTE = "home/customer/{customerId}/history"
private const val HOME_PACKAGE_LEDGER_ROUTE = "home/customer/{customerId}/package/{packageId}"

/** An opened database is required before creating accounting screens or querying Room. */
private sealed interface DatabaseStartupState {
    data object Loading : DatabaseStartupState
    data object Ready : DatabaseStartupState
    data object Failed : DatabaseStartupState
}

private const val DATABASE_STARTUP_TAG = "NajimDatabaseStartup"
private const val NAVIGATION_PERF_TAG = "NajimNavigationPerf"

private fun Context.hostActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        val base = current.baseContext
        if (base === current) break
        current = base
    }
    return current as? Activity
}

/** One main screen, with Settings accessible from the top-right icon. */
@Composable
fun RootNavGraph(settings: NajimSettings, settingsStore: SettingsStore, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val applicationContext = context.applicationContext
    val activity = remember(context) { context.hostActivity() }
    val container = remember(applicationContext) { AppContainer.getInstance(applicationContext) }

    // Legacy alert migration is independent of the accounting database. Never
    // launch it on the UI thread, and re-check if the saved setting changes.
    LaunchedEffect(applicationContext, settings.alerts) {
        if (settings.alerts != DebtAlertOptions()) {
            try {
                withContext(Dispatchers.IO) {
                    settingsStore.updateAlerts(DebtAlertOptions())
                    LocalAlertCoordinator(applicationContext).reconcile(DebtAlertOptions())
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w(DATABASE_STARTUP_TAG, "Legacy alert cleanup failed", failure)
            }
        }
    }

    val screenFactory = remember(container) {
        NajimScreenViewModelFactory(container, applicationContext)
    }
    val securityViewModel: SecurityViewModel = viewModel(factory = screenFactory)
    val security by securityViewModel.state.collectAsState()

    DisposableEffect(activity, securityViewModel) {
        val owner = activity as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> securityViewModel.onBackground()
                Lifecycle.Event.ON_START -> securityViewModel.onForeground()
                else -> Unit
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    SideEffect {
        activity?.window?.let { window ->
            val flag = WindowManager.LayoutParams.FLAG_SECURE
            val needsProtection = !security.ready ||
                (security.configured && security.policy.isEnabled)
            val currentlyProtected = (window.attributes.flags and flag) != 0
            // Avoid repeatedly requesting an unchanged Window flag during navigation.
            if (needsProtection && !currentlyProtected) window.addFlags(flag)
            else if (!needsProtection && currentlyProtected) window.clearFlags(flag)
        }
    }

    if (!security.ready) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    if (security.locked) {
        Box(
            modifier = modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(
                    MaterialTheme.colorScheme.background,
                    MaterialTheme.colorScheme.surfaceContainerLow
                ))
            )
        ) {
            LoginScreen(viewModel = securityViewModel)
        }
        return
    }

    val welcomeScope = rememberCoroutineScope()
    var finishingWelcome by remember { mutableStateOf(false) }
    if (!settings.onboardingFinished) {
        WelcomeScreen(
            busy = finishingWelcome,
            onFinish = {
                if (!finishingWelcome) {
                    finishingWelcome = true
                    welcomeScope.launch {
                        try { settingsStore.finishOnboarding() }
                        finally { finishingWelcome = false }
                    }
                }
            }
        )
        return
    }

    // Avoid simultaneous first-opens from multiple Room observers and the
    // pre-warm coroutine. The business screens must only start after SQLCipher
    // opens successfully. A failed open is NEVER treated as an empty database.
    var databaseStartup by remember(container) {
        mutableStateOf<DatabaseStartupState>(DatabaseStartupState.Loading)
    }
    var databaseAttempt by remember(container) { mutableIntStateOf(0) }
    LaunchedEffect(container, databaseAttempt) {
        databaseStartup = DatabaseStartupState.Loading
        val startedAt = SystemClock.elapsedRealtime()
        try {
            withContext(Dispatchers.IO) { container.warmUpDatabase() }
            val openDurationMs = SystemClock.elapsedRealtime() - startedAt
            Log.i(DATABASE_STARTUP_TAG, "Encrypted database ready in ${openDurationMs}ms")
            NajimDiagnostics.databaseOpened(openDurationMs)
            databaseStartup = DatabaseStartupState.Ready
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            // Never log credentials or keys; the exception is useful for logcat.
            Log.e(DATABASE_STARTUP_TAG, "Database open failed; retry is available", failure)
            NajimDiagnostics.databaseFailure(failure.javaClass.simpleName)
            databaseStartup = DatabaseStartupState.Failed
        }
    }

    when (databaseStartup) {
        DatabaseStartupState.Loading -> {
            Box(modifier = modifier.fillMaxSize(),
                contentAlignment = androidx.compose.ui.Alignment.Center) {
                Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("جارٍ تهيئة قاعدة البيانات…")
                }
            }
            return
        }
        DatabaseStartupState.Failed -> {
            Box(modifier = modifier.fillMaxSize(),
                contentAlignment = androidx.compose.ui.Alignment.Center) {
                Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(24.dp)) {
                    Text("تعذر فتح قاعدة البيانات", style = MaterialTheme.typography.titleLarge)
                    Text("لم يتم حذف أو إعادة إنشاء أي بيانات. تحقق من مساحة التخزين، ثم أعد المحاولة.")
                    Button(onClick = { databaseAttempt++ }) {
                        Text("إعادة المحاولة")
                    }
                }
            }
            return
        }
        DatabaseStartupState.Ready -> Unit
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // Measure only explicitly requested navigations. Avoid per-frame listeners and
    // additional Room observers: these diagnostics are cheap even on older phones.
    var pendingTabFrame by remember { mutableStateOf<Pair<String, Long>?>(null) }
    LaunchedEffect(currentRoute, pendingTabFrame) {
        val pending = pendingTabFrame
        if (pending != null && currentRoute == pending.first) {
            withFrameNanos { /* First composed frame for the destination. */ }
            val elapsedMs = SystemClock.elapsedRealtime() - pending.second
            if (pendingTabFrame == pending) {
                if (elapsedMs >= 200L) {
                    Log.w(NAVIGATION_PERF_TAG, "Slow tab frame: ${pending.first} ${elapsedMs}ms")
                } else {
                    Log.d(NAVIGATION_PERF_TAG, "Tab frame: ${pending.first} ${elapsedMs}ms")
                }
                NajimDiagnostics.navigationFrame(
                    when (pending.first) {
                        RootDestination.HOME.route -> "الرئيسية"
                        RootDestination.SETTINGS.route -> "الإعدادات"
                        HOME_CUSTOMER_ROUTE -> "تفاصيل العميل"
                        HOME_PACKAGE_LEDGER_ROUTE -> "تفاصيل الفئة"
                        else -> "شاشة أخرى"
                    }, elapsedMs
                )
                pendingTabFrame = null
            }
        }
    }
    NavHost(
            navController = navController,
            startDestination = RootDestination.HOME.route,
            modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            // A full-page cross-fade draws BOTH destinations simultaneously.
            // Direct transitions avoid compositing two large reactive screens
            // while SQLCipher observers update after a customer/account action.
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None }
        ) {
            composable(RootDestination.HOME.route) {
                val homeViewModel: HomeViewModel = viewModel(factory = screenFactory)
                // Created only on home; its database observers are collected lazily
                // when management dialogs open, avoiding duplicate startup queries.
                val managementViewModel: ManagementViewModel = viewModel(factory = screenFactory)
                HomeScreen(
                    viewModel = homeViewModel,
                    managementViewModel = managementViewModel,
                    onOpenSettings = {
                        pendingTabFrame = RootDestination.SETTINGS.route to SystemClock.elapsedRealtime()
                        navController.navigate(RootDestination.SETTINGS.route) { launchSingleTop = true }
                    },
                    onOpenCustomer = { customerId ->
                        pendingTabFrame = HOME_CUSTOMER_ROUTE to SystemClock.elapsedRealtime()
                        navController.navigate("home/customer/" + Uri.encode(customerId)) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(RootDestination.SETTINGS.route) {
                SettingsScreen(
                    securityViewModel = securityViewModel,
                    settingsStore = settingsStore,
                    settings = settings,
                    container = container,
                    onBack = {
                        // Diagnose return navigation without changing back-stack behavior.
                        pendingTabFrame = RootDestination.HOME.route to SystemClock.elapsedRealtime()
                        navController.popBackStack()
                    }
                )
            }

            composable(
                route = HOME_CUSTOMER_ROUTE,
                arguments = listOf(navArgument("customerId") { type = NavType.StringType })
            ) { entry ->
                val customerId = requireNotNull(entry.arguments?.getString("customerId"))
                val homeOwner = remember(entry) {
                    navController.getBackStackEntry(RootDestination.HOME.route)
                }
                val homeViewModel: HomeViewModel = viewModel(
                    viewModelStoreOwner = homeOwner,
                    factory = screenFactory
                )
                CustomerDetailsScreen(
                    viewModel = homeViewModel,
                    customerId = customerId,
                    onBack = {
                        pendingTabFrame = RootDestination.HOME.route to SystemClock.elapsedRealtime()
                        navController.popBackStack()
                    },
                    onOpenHistory = {
                        navController.navigate("home/customer/" + Uri.encode(customerId) + "/history") {
                            launchSingleTop = true
                        }
                    },
                    onOpenPackage = { packageId ->
                        pendingTabFrame = HOME_PACKAGE_LEDGER_ROUTE to SystemClock.elapsedRealtime()
                        navController.navigate(
                            "home/customer/" + Uri.encode(customerId) +
                                "/package/" + Uri.encode(packageId)
                        ) { launchSingleTop = true }
                    }
                )
            }

            composable(
                route = HOME_SITE_HISTORY_ROUTE,
                arguments = listOf(navArgument("customerId") { type = NavType.StringType })
            ) { entry ->
                val customerId = requireNotNull(entry.arguments?.getString("customerId"))
                val homeOwner = remember(entry) { navController.getBackStackEntry(RootDestination.HOME.route) }
                val homeViewModel: HomeViewModel = viewModel(viewModelStoreOwner = homeOwner, factory = screenFactory)
                SiteHistoryScreen(homeViewModel, customerId, onBack = { navController.popBackStack() })
            }

            composable(
                route = HOME_PACKAGE_LEDGER_ROUTE,
                arguments = listOf(
                    navArgument("customerId") { type = NavType.StringType },
                    navArgument("packageId") { type = NavType.StringType }
                )
            ) { entry ->
                val customerId = requireNotNull(entry.arguments?.getString("customerId"))
                val packageId = requireNotNull(entry.arguments?.getString("packageId"))
                val homeOwner = remember(entry) {
                    navController.getBackStackEntry(RootDestination.HOME.route)
                }
                val homeViewModel: HomeViewModel = viewModel(
                    viewModelStoreOwner = homeOwner,
                    factory = screenFactory
                )
                PackageLedgerScreen(
                    viewModel = homeViewModel,
                    customerId = customerId,
                    packageId = packageId,
                    onBack = {
                        pendingTabFrame = HOME_CUSTOMER_ROUTE to SystemClock.elapsedRealtime()
                        navController.popBackStack()
                    }
                )
            }
        }
}

/** App data services stay unchanged; login owns a separate Keystore-backed store. */
private class NajimScreenViewModelFactory(
    private val container: AppContainer,
    context: Context
) : ViewModelProvider.Factory {
    private val applicationContext = context.applicationContext
    private val loginManager by lazy { LoginSessionManager(applicationContext) }

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass == SecurityViewModel::class.java -> SecurityViewModel(loginManager) as T
        modelClass == HomeViewModel::class.java -> container.newHomeViewModel() as T
        modelClass == ManagementViewModel::class.java -> container.newManagementViewModel() as T
        else -> throw IllegalArgumentException("Unsupported ViewModel: ${modelClass.name}")
    }
}