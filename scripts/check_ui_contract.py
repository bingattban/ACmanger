#!/usr/bin/env python3
"""Offline source-contract checks used before the Android Gradle build."""
from pathlib import Path
root = Path(__file__).resolve().parents[1]
src = root / 'app/src/main/java/com/najimwifi/app'
read = lambda name: (src / name).read_text(encoding='utf-8')
app_root = read('NajimWifiApp.kt')
assert 'import androidx.activity.compose.LocalActivity' in app_root
assert 'val hostActivity = LocalActivity.current' in app_root
assert 'LocalContext.current as? Activity' not in app_root
assert 'val context = LocalContext.current.applicationContext' in app_root
nav = read('ui/navigation/RootNavGraph.kt')
routes = read('ui/navigation/Routes.kt')
home = read('ui/home/HomeScreen.kt')
dialogs = read('ui/home/HomeCatalogDialogs.kt')
card = read('ui/home/PackageBalanceCard.kt')
settings = read('ui/settings/SettingsScreen.kt')
assert 'NavigationBar(' not in nav and 'bottomBar =' not in nav
assert 'MANAGEMENT(' not in routes
assert 'HOME("home")' in routes and 'SETTINGS("settings")' in routes
assert 'OPERATIONS(' not in routes and 'onOpenOperations' not in home
assert 'onOpenSettings' in home and nav.count('navController.popBackStack()') >= 3
for action in ['ADD_CUSTOMER', 'EDIT_CUSTOMERS', 'ADD_PACKAGE', 'EDIT_PACKAGES']:
    assert action in home and action in dialogs
for editor in ['CustomerEditorDialog(', 'PackageEditorDialog(', 'CustomerListScreen(', 'PackageListScreen(', 'RemovalDialog(']:
    assert editor in dialogs
assert 'val PACKAGE_CARD_WIDTH = 90.dp' in card
assert 'val PACKAGE_CARD_HEIGHT = 115.dp' in card
assert 'LazyColumn(' in settings
# Settings title must be geometrically centered, regardless of the RTL back icon.
header = settings.split('item(key = "settings_header")', 1)[1].split('item(key = "section_0")', 1)[0]
assert 'Box(' in header and 'modifier = Modifier.align(Alignment.Center)' in header
assert 'Modifier.align(Alignment.CenterStart)' in header
assert '(5f * 160f / 25.4f).dp' in settings
assert '.offset(y = SettingsTitleDownOffset)' in header
assert 'modifier = Modifier.weight(1f)' not in header
assert 'const val TRANSIENT_FEEDBACK_MILLIS = 3_000L' in read('ui/common/UiFeedback.kt')
for name in ['ui/home/HomeScreen.kt', 'ui/home/CustomerDetailsScreen.kt', 'ui/security/LoginScreen.kt', 'MainActivity.kt']:
    assert 'TRANSIENT_FEEDBACK_MILLIS' in read(name), name
backup_ui = read('ui/settings/BackupSettingsSection.kt')
assert 'requirePhrase' not in backup_ui and 'restoreAnswer' not in backup_ui
assert 'local.restoreBackup(requireNotNull(pendingUri), ready, confirmed = true)' in backup_ui
assert 'LegacyBackupAccess.detect(context, uri)' in backup_ui
assert 'LegacyBackupAccess.savedCredential(context)' in backup_ui
assert 'BackupDialogRoute.LEGACY' in backup_ui and 'local.restoreLegacyBackup(' in backup_ui
assert 'BackupFeedbackDialog(feedback, issue != null' in backup_ui
assert 'BackupDialogRoute.PREVIEW' in backup_ui and 'BackupDialogRoute.FEEDBACK' in backup_ui
assert 'local.createBackup(uri)' in backup_ui
assert 'record.delete()' not in read('backup/BackupScheduler.kt')
assert 'BackupRetentionPolicy.cleanupCandidates(all, keep)' in read('backup/DriveBackupClient.kt')
assert '_portable.njbak' in backup_ui and '_portable.njbak' in read('backup/BackupWorker.kt')
assert 'drive.verifyAccess(access)' in backup_ui and 'verifyConnection' in backup_ui
assert 'val feedback = issue ?: notice' in backup_ui
assert 'TRANSIENT_FEEDBACK_MILLIS' not in backup_ui
# The previous admin screen has been retired entirely; only the removal dialog remains.
management_dir = src / 'ui/management'
assert not (management_dir / 'ManagementScreen.kt').exists()
assert sum(f.read_text(encoding='utf-8').count('fun RemovalDialog(')
           for f in management_dir.glob('*.kt')) == 1
assert 'Room.databaseBuilder(' in read('data/local/NajimDatabase.kt')
assert 'SupportOpenHelperFactory(' in read('security/EncryptedDatabaseSupport.kt')

# Edit dialogs no longer expose creation through top buttons or empty-state links.
assert dialogs.count('onAdd = {},') == 2
assert dialogs.count('allowAdd = false,') == 2
for name in ['ui/management/PackageListScreen.kt', 'ui/management/CustomerListScreen.kt']:
    listing = read(name)
    assert 'allowAdd: Boolean = true' in listing
    assert 'if (allowAdd) Button(' in listing
    assert 'onAction = if (allowAdd && query.isEmpty()) onAdd else null' in listing
# Fast settings entry, with heavyweight optional controls loaded on demand.
assert '.offset(y = 6.dp + SettingsBackAdditionalOffset)' in settings
assert '(3f * 160f / 25.4f).dp' in settings
assert 'keyboardType = KeyboardType.Number' in read('ui/home/DeliveryDialog.kt')
assert 'keyboardType = KeyboardType.Number' in read('ui/home/SettlementDialog.kt')
assert 'balanceAfter != null' in read('ui/home/DeliveryDialog.kt')
assert 'ملخص المحاسبة قبل التأكيد' in read('ui/home/SettlementDialog.kt')
assert 'onRemainingChanged("0")' in read('ui/home/SettlementDialog.kt')
assert 'withContext(Dispatchers.IO)' in settings
assert 'if (securityExpanded)' in settings and 'if (backupExpanded)' in settings
assert 'showTitle = false' in settings
assert 'if (showTitle)' in read('ui/settings/BackupSettingsSection.kt')
assert nav.count('EnterTransition.None') == 2 and nav.count('ExitTransition.None') == 2
assert 'fadeIn(' not in nav and 'fadeOut(' not in nav
assert 'NajimDiagnostics.navigationFrame(' in nav
assert 'NajimDiagnostics.databaseOpened(' in nav
# Short navigation visits must not reopen all three Room observers repeatedly.
vm = read('ui/home/HomeViewModel.kt')
assert 'SharingStarted.WhileSubscribed(homeObserverStopTimeoutMs)' in vm
assert 'private val homeObserverStopTimeoutMs = 60_000L' in vm
assert 'NajimDiagnostics.homeObserverStarted(homeObserverStarts)' in vm
assert 'fun homeObserverStarted(subscriptionNumber: Int)' in read('diagnostics/NajimDiagnostics.kt')
# Customer and package-ledger streams remain short-lived to avoid background load.
assert vm.count('SharingStarted.WhileSubscribed(5_000L)') == 2
assert 'HOME_CUSTOMER_ROUTE to SystemClock.elapsedRealtime()' in nav
assert 'HOME_SITE_HISTORY_ROUTE to SystemClock.elapsedRealtime()' in nav
assert 'HOME_PACKAGE_LEDGER_ROUTE' not in nav and 'PackageLedgerScreen(' not in nav
assert not (src / 'ui/home/PackageLedgerScreen.kt').exists()
customer_details = read('ui/home/CustomerDetailsScreen.kt')
assert 'onOpenPackage' not in customer_details and 'SimpleAction.CHOOSE' in customer_details
assert 'ManualBalanceDialog(' in customer_details
assert 'initialPackageId = chosen.pkg.id' in customer_details
assert 'MANUAL_ADJUSTMENT' in read('data/repository/ManualBalanceRepository.kt')
assert 'fun adjustedBalance(' in read('domain/model/ManualBalance.kt')
assert 'section_diagnostics' in settings and 'DiagnosticsDialog(' in settings
log_viewer = read('ui/settings/DiagnosticsDialog.kt')
log_core = read('diagnostics/NajimDiagnostics.kt')
assert 'NajimDiagnostics.revision.collectAsState()' in log_viewer
assert 'Intent.ACTION_SEND' in log_viewer and 'setText(AnnotatedString(content))' in log_viewer
assert 'ActivityResultContracts.CreateDocument("text/plain")' in log_viewer
assert 'private const val MAX_ROWS = 160' in log_core
assert 'Log.i(TAG, message)' in log_core and 'Log.w(TAG, message)' in log_core
assert 'READ_LOGS' not in (root / 'app/src/main/AndroidManifest.xml').read_text(encoding='utf-8')
assert 'needsProtection && !currentlyProtected' in nav

# Responsive operation dialogs must preserve all financial actions and card sizes on Home.
for name in ['DeliveryDialog.kt', 'SettlementDialog.kt']:
    operation_dialog = read('ui/home/' + name)
    assert 'DialogProperties(usePlatformDefaultWidth = false)' in operation_dialog, name
    assert 'Modifier.fillMaxWidth(0.92f).widthIn(max = 500.dp)' in operation_dialog, name
    assert 'if (!busy && !submitted) onDismiss()' in operation_dialog, name
    assert 'onConfirm(' in operation_dialog, name
picker = read('ui/home/DialogPackageGrid.kt')
assert 'BoxWithConstraints(' in picker and 'val tileWidth = (maxWidth - 10.dp) / columns' in picker
assert 'cardWidth = tileWidth' in picker and 'cardHeight = 110.dp' in picker
assert 'cardWidth: Dp = PACKAGE_CARD_WIDTH' in card
assert 'cardHeight: Dp = PACKAGE_CARD_HEIGHT' in card

print('OK: direct navigation, privacy-safe log diagnostics, standard Android Logcat tags, financial dialogs, centered settings title and DB safety')
