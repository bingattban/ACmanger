package com.najimwifi.app.data.settings

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import com.najimwifi.app.domain.service.DebtAlertOptions
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first

/** Non-secret UI preferences only. Authentication remains in CredentialStore. */
enum class AppearanceMode { SYSTEM, LIGHT, DARK }

data class NajimSettings(
    val businessHeader: String = "",
    val appearance: AppearanceMode = AppearanceMode.SYSTEM,
    val onboardingFinished: Boolean = false,
    val alerts: DebtAlertOptions = DebtAlertOptions(),
    val packageOrder: PackageOrder = PackageOrder()
)

private val Context.najimSettingsDataStore by preferencesDataStore(name = "najim_settings")

class SettingsStore(context: Context) {
    private val store = context.applicationContext.najimSettingsDataStore

    private object Keys {
        val HEADER = stringPreferencesKey("business_header_v1")
        val APPEARANCE = stringPreferencesKey("appearance_mode_v1")
        val ONBOARDING = booleanPreferencesKey("onboarding_finished_v1")
        val PACKAGE_SORT = stringPreferencesKey("package_sort_v1")
        val PACKAGE_ASCENDING = booleanPreferencesKey("package_sort_ascending_v1")
        val ALERT_DEBT = booleanPreferencesKey("alert_debt_enabled_v1")
        val ALERT_MINIMUM = longPreferencesKey("alert_minimum_debt_minor_v1")
        val ALERT_DELAY = booleanPreferencesKey("alert_settlement_delay_enabled_v1")
        val ALERT_DAYS = intPreferencesKey("alert_overdue_days_v1")
        val ALERT_SYSTEM = booleanPreferencesKey("alert_system_notification_enabled_v1")
    }

    val settings: Flow<NajimSettings> = store.data.map { prefs ->
        NajimSettings(
            businessHeader = prefs[Keys.HEADER].orEmpty(),
            appearance = AppearanceMode.entries.firstOrNull { it.name == prefs[Keys.APPEARANCE] }
                ?: AppearanceMode.SYSTEM,
            onboardingFinished = prefs[Keys.ONBOARDING] ?: false,
            packageOrder = PackageOrder(
                PackageSortKey.entries.firstOrNull { it.name == prefs[Keys.PACKAGE_SORT] } ?: PackageSortKey.VALUE,
                prefs[Keys.PACKAGE_ASCENDING] ?: true
            ),
            alerts = DebtAlertOptions(
                debtEnabled = prefs[Keys.ALERT_DEBT] ?: false,
                minimumDebtMinor = (prefs[Keys.ALERT_MINIMUM] ?: 10_000L).coerceAtLeast(1L),
                settlementDelayEnabled = prefs[Keys.ALERT_DELAY] ?: false,
                overdueAfterDays = (prefs[Keys.ALERT_DAYS] ?: 7).coerceIn(1, 365),
                systemNotificationsEnabled = prefs[Keys.ALERT_SYSTEM] ?: false
            )
        )
    }

    /** An allow-listed snapshot for authenticated portable backups. */
    suspend fun portableSnapshot(): ByteArray =
        PortableSettingsCodec.encode(settings.first().copy(alerts = DebtAlertOptions()))

    /** One atomic DataStore edit. OS notification permission is device-specific. */
    suspend fun restorePortable(raw: ByteArray) {
        val (portable, hasPackageOrder) = PortableSettingsCodec.decodeVersioned(raw)
        store.edit {
            it[Keys.HEADER] = portable.businessHeader
            if (hasPackageOrder) {
                it[Keys.PACKAGE_SORT] = portable.packageOrder.key.name
                it[Keys.PACKAGE_ASCENDING] = portable.packageOrder.ascending
            }
            it[Keys.ALERT_DEBT] = false
            it[Keys.ALERT_MINIMUM] = DebtAlertOptions().minimumDebtMinor
            it[Keys.ALERT_DELAY] = false
            it[Keys.ALERT_DAYS] = DebtAlertOptions().overdueAfterDays
            // Retired alerts must never be re-enabled by a historical backup.
            it[Keys.ALERT_SYSTEM] = false
        }
    }

    suspend fun setPackageOrder(order: PackageOrder) {
        store.edit {
            it[Keys.PACKAGE_SORT] = order.key.name
            it[Keys.PACKAGE_ASCENDING] = order.ascending
        }
    }

    suspend fun setAppearance(mode: AppearanceMode) {
        store.edit { it[Keys.APPEARANCE] = mode.name }
    }

    suspend fun finishOnboarding() {
        store.edit { it[Keys.ONBOARDING] = true }
    }

    suspend fun updateAlerts(options: DebtAlertOptions) {
        store.edit {
            it[Keys.ALERT_DEBT] = options.debtEnabled
            it[Keys.ALERT_MINIMUM] = options.minimumDebtMinor
            it[Keys.ALERT_DELAY] = options.settlementDelayEnabled
            it[Keys.ALERT_DAYS] = options.overdueAfterDays
            it[Keys.ALERT_SYSTEM] = options.systemNotificationsEnabled
        }
    }
}

/**
 * Portable settings are deliberately allow-listed. Credentials, SQLCipher keys,
 * Google tokens, WorkManager schedules and recovery phrases are NEVER included.
 * The format has no filesystem paths and does not deserialize arbitrary objects.
 */
object PortableSettingsCodec {
    private const val VERSION = 2
    private const val LIMIT = 16 * 1024

    fun encode(value: NajimSettings): ByteArray {
        validate(value)
        val out = java.io.ByteArrayOutputStream()
        java.io.DataOutputStream(out).use { bytes ->
            bytes.writeInt(VERSION)
            bytes.writeUTF(value.businessHeader)
            bytes.writeBoolean(value.alerts.debtEnabled)
            bytes.writeLong(value.alerts.minimumDebtMinor)
            bytes.writeBoolean(value.alerts.settlementDelayEnabled)
            bytes.writeInt(value.alerts.overdueAfterDays)
            bytes.writeBoolean(value.alerts.systemNotificationsEnabled)
            bytes.writeUTF(value.packageOrder.key.name)
            bytes.writeByte(if (value.packageOrder.ascending) 1 else 0)
        }
        return out.toByteArray().also {
            require(it.size in 1..LIMIT) { "حجم التفضيلات المحمولة غير صالح" }
        }
    }

    fun decode(raw: ByteArray): NajimSettings = decodeVersioned(raw).first

    internal fun decodeVersioned(raw: ByteArray): Pair<NajimSettings, Boolean> {
        require(raw.size in 1..LIMIT) { "حجم إعدادات النسخة الاحتياطية غير صالح" }
        val input = java.io.DataInputStream(java.io.ByteArrayInputStream(raw))
        val version = input.readInt()
        require(version == 1 || version == VERSION) { "إصدار إعدادات النسخة غير مدعوم" }
        val base = NajimSettings(
            businessHeader = input.readUTF(),
            alerts = DebtAlertOptions(
                debtEnabled = input.readBoolean(),
                minimumDebtMinor = input.readLong(),
                settlementDelayEnabled = input.readBoolean(),
                overdueAfterDays = input.readInt(),
                systemNotificationsEnabled = input.readBoolean()
            )
        )
        val value = if (version == VERSION) {
            val key = PackageSortKey.valueOf(input.readUTF())
            val direction = input.readUnsignedByte()
            require(direction == 0 || direction == 1) { "اتجاه ترتيب الباقات غير صالح" }
            base.copy(packageOrder = PackageOrder(key, direction == 1))
        } else base
        require(input.read() == -1) { "بيانات إعدادات إضافية غير متوقعة" }
        validate(value)
        return value to (version == VERSION)
    }

    private fun validate(value: NajimSettings) {
        require(value.businessHeader.length <= 80 &&
            value.businessHeader.none(Char::isISOControl)) {
            "اسم المنشأة غير صالح في النسخة"
        }
        require(value.alerts.minimumDebtMinor > 0L &&
            value.alerts.overdueAfterDays in 1..365)
    }
}
