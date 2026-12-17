package com.najimwifi.app.ui.settings

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.najimwifi.app.R
import com.najimwifi.app.BuildConfig
import com.najimwifi.app.data.di.AppContainer
import com.najimwifi.app.data.settings.AppearanceMode
import com.najimwifi.app.data.settings.NajimSettings
import com.najimwifi.app.data.settings.SettingsStore
import com.najimwifi.app.ui.security.LoginScreen
import com.najimwifi.app.ui.security.SecurityViewModel
import com.najimwifi.app.ui.theme.StitchPanel
import com.najimwifi.app.ui.theme.najimCardBorder
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reuse the package version across repeated Settings navigations in this process. */
private object SettingsVersionCache {
    @Volatile var value: String? = null
}

/** 3 mm expressed in Android density-independent pixels (160 dp per inch). */
private val SettingsBackAdditionalOffset = (3f * 160f / 25.4f).dp

/** Move only the centered title down 5 mm; the back button keeps its approved position. */
private val SettingsTitleDownOffset = (5f * 160f / 25.4f).dp

/** One scrollable settings page: appearance, login and encrypted backup. */
@Composable
fun SettingsScreen(
    securityViewModel: SecurityViewModel,
    settingsStore: SettingsStore,
    settings: NajimSettings,
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // The package version is constant during this process. Read it once on IO,
    // so repeated entries into Settings do not repeat PackageManager binder work.
    var versionName by remember(context.packageName) {
        mutableStateOf(SettingsVersionCache.value ?: "…")
    }
    LaunchedEffect(context.packageName) {
        val cached = SettingsVersionCache.value
        if (cached != null) {
            versionName = cached
        } else {
            val loaded = withContext(Dispatchers.IO) {
                try {
                    val info = if (Build.VERSION.SDK_INT >= 33) {
                        context.packageManager.getPackageInfo(
                            context.packageName, PackageManager.PackageInfoFlags.of(0)
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        context.packageManager.getPackageInfo(context.packageName, 0)
                    }
                    info.versionName ?: "غير معروف"
                } catch (_: Exception) {
                    "غير معروف"
                }
            }
            SettingsVersionCache.value = loaded
            versionName = loaded
        }
    }
    // Compose the complex security/backup forms only when the user opens them.
    // Keeps their actions and stored settings intact without a first-frame cost.
    var securityExpanded by rememberSaveable { mutableStateOf(false) }
    var backupExpanded by rememberSaveable { mutableStateOf(false) }
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }

    // Lazy composition keeps the expensive backup/settings sections off the
    // first navigation frame; the screens and state behavior are unchanged.
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "settings_header") {
            // Center the title across the entire screen width, independently of
            // the back button; Row(weight=1f) used to offset it horizontally.
            Box(
                modifier = Modifier.fillMaxWidth().padding(bottom = SettingsBackAdditionalOffset + SettingsTitleDownOffset),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "الإعدادات",
                    modifier = Modifier.align(Alignment.Center)
                        .offset(y = SettingsTitleDownOffset),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.CenterStart)
                        .offset(y = 6.dp + SettingsBackAdditionalOffset)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "الرجوع إلى الرئيسية")
                }
            }
        }

        item(key = "section_0") {
        StitchPanel {
            Text(
                "مظهر التطبيق",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                "يتغير المظهر فورًا؛ وتتحدث أيقونة الشاشة الرئيسية بعد مغادرة التطبيق.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val current = settings.appearance
            val modes = listOf(AppearanceMode.LIGHT, AppearanceMode.DARK, AppearanceMode.SYSTEM)
            val titles = listOf("نهاري", "ليلي", "تلقائي")
            val icons = listOf(Icons.Rounded.LightMode, Icons.Rounded.DarkMode, Icons.Rounded.SettingsBrightness)

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                modes.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = current == mode,
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 3),
                        onClick = { scope.launch { settingsStore.setAppearance(mode) } },
                        icon = { Icon(icons[index], null, Modifier.size(18.dp)) }
                    ) {
                        Text(
                            titles[index],
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        }

        item(key = "package_order") {
            PackageOrderingSection(settings.packageOrder) { order ->
                scope.launch { settingsStore.setPackageOrder(order) }
            }
        }

        item(key = "section_1") {
            StitchPanel {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { securityExpanded = !securityExpanded },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "حماية التطبيق",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        if (securityExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (securityExpanded) "إخفاء إعدادات الحماية" else "عرض إعدادات الحماية"
                    )
                }
                if (securityExpanded) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    LoginScreen(viewModel = securityViewModel, embedded = true)
                }
            }
        }

        item(key = "section_2") {
            StitchPanel {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { backupExpanded = !backupExpanded },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "النسخ الاحتياطي والاستعادة",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        if (backupExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (backupExpanded) "إخفاء النسخ الاحتياطي" else "عرض النسخ الاحتياطي"
                    )
                }
                if (backupExpanded) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    BackupSettingsSection(container = container, showTitle = false)
                }
            }
        }

        if (BuildConfig.DEBUG) item(key = "section_diagnostics") {
            StitchPanel {
                Text(
                    "سجل التشخيص والأداء",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "يعرض أوقات التنقل وفتح قاعدة البيانات دون أسماء العملاء أو أرصدتهم. " +
                        "وتظهر رسائل NajimPerf أيضًا في Android Logcat عند توفر قارئ للسجلات.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = { showDiagnostics = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), border = najimCardBorder()) {
                    Text("عرض سجل التطبيق ونسخه أو مشاركته")
                }
            }
        }

        item(key = "section_3") {
        StitchPanel {
            Text(
                "حول التطبيق",
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            RowInfo("اسم التطبيق", stringResource(R.string.app_name))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                modifier = Modifier.padding(vertical = 4.dp)
            )
            RowInfo("إصدار التطبيق", versionName, highlightValue = true)
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                modifier = Modifier.padding(vertical = 4.dp)
            )
            Text(
                "فكرة وبرمجة /",
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
            Text(
                "سعيد بن قطبان",
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.primary
            )
        }
        }
    }
    if (BuildConfig.DEBUG && showDiagnostics) {
        DiagnosticsDialog(onDismiss = { showDiagnostics = false })
    }

}

/** Read-only about rows avoid accidental edits to the APK identity. */
@Composable
private fun RowInfo(label: String, value: String, highlightValue: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (highlightValue) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}