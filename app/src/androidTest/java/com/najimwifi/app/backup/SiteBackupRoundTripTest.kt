package com.najimwifi.app.backup

import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.najimwifi.app.data.local.NajimDatabase
import com.najimwifi.app.data.local.entity.CustomerEntity
import com.najimwifi.app.data.local.entity.PackageEntity
import com.najimwifi.app.data.repository.AccountingRepositoryImpl
import com.najimwifi.app.data.repository.ManualBalanceRepository
import com.najimwifi.app.data.repository.SiteHistoryRepository
import com.najimwifi.app.data.repository.SalesSummaryRepository
import com.najimwifi.app.data.settings.SettingsStore
import com.najimwifi.app.data.settings.PortableSettingsCodec
import com.najimwifi.app.data.settings.PackageOrder
import com.najimwifi.app.data.settings.PackageSortKey
import com.najimwifi.app.domain.service.DebtAlertOptions
import kotlinx.coroutines.flow.first
import com.najimwifi.app.domain.contract.DeliveryRequest
import com.najimwifi.app.domain.contract.SettlementCountInput
import com.najimwifi.app.domain.contract.SettlementRequest
import com.najimwifi.app.domain.model.*
import com.najimwifi.app.security.EncryptedDatabaseSupport
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises the production SQLCipher, backup, preview and restore paths.
 * Runs only with explicit CI opt-in on a fresh debug emulator installation.
 * Never clears or replaces an existing database before the test. */
@RunWith(AndroidJUnit4::class)
class SiteBackupRoundTripTest {
    @Test fun encryptedBackupRestoresManualBalancesAndHiddenHistory() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Context>()
        require(InstrumentationRegistry.getArguments().getString("allowFreshBackupTest") == "true")
        require(app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0)
        require(Build.FINGERPRINT.contains("generic", ignoreCase = true) ||
            Build.MODEL.contains("sdk", ignoreCase = true) ||
            Build.HARDWARE.contains("ranchu", ignoreCase = true)) { "Fresh emulator required" }
        val databaseFile = app.getDatabasePath(EncryptedDatabaseSupport.DATABASE_NAME)
        val keyRecord = File(app.noBackupFilesDir, "najim_room_wrapped_key_v1.bin")
        val rescueDir = File(app.noBackupFilesDir, "najim_restore_rescue")
        require(!databaseFile.exists() && !keyRecord.exists() && !rescueDir.exists() &&
            listOf("-wal", "-shm", "-journal").none { File(databaseFile.path + it).exists() }) {
            "Existing data detected; refusing to run backup acceptance test"
        }
        val legacyAlias = "najim_scheduled_backup_phrase_v1"
        val legacyRecord = android.util.AtomicFile(File(app.noBackupFilesDir, "$legacyAlias.bin"))
        val legacyStore = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        require(!legacyStore.containsAlias(legacyAlias) && !legacyRecord.baseFile.exists() &&
            !File(legacyRecord.baseFile.path + ".bak").exists() && !File(legacyRecord.baseFile.path + ".new").exists()) {
            "Existing legacy recovery material detected; refusing fresh emulator test"
        }
        val backupFile = File.createTempFile("site_roundtrip_", ".njbak", app.cacheDir)
        val phrase = "CI isolated backup acceptance 2026".toCharArray()
        val initialSettings = SettingsStore(app).portableSnapshot()
        var opened: NajimDatabase? = null
        try {
            // Old portable preferences must not reactivate retired financial alerts.
            val store = SettingsStore(app)
            val previousAlerts = DebtAlertOptions(debtEnabled = true, settlementDelayEnabled = true, systemNotificationsEnabled = true)
            val order = PackageOrder(PackageSortKey.CARD_COUNT, false)
            store.setPackageOrder(order)
            // Actual V1 bytes: old backups must leave destination order untouched.
            val oldPreferences = java.io.ByteArrayOutputStream().also { out ->
                java.io.DataOutputStream(out).use { data ->
                    data.writeInt(1)
                    data.writeUTF("اختبار")
                    data.writeBoolean(previousAlerts.debtEnabled)
                    data.writeLong(previousAlerts.minimumDebtMinor)
                    data.writeBoolean(previousAlerts.settlementDelayEnabled)
                    data.writeInt(previousAlerts.overdueAfterDays)
                    data.writeBoolean(previousAlerts.systemNotificationsEnabled)
                }
            }.toByteArray()
            store.restorePortable(oldPreferences)
            assertEquals("اختبار", store.settings.first().businessHeader)
            assertEquals(DebtAlertOptions(), store.settings.first().alerts)
            assertEquals(DebtAlertOptions(), PortableSettingsCodec.decode(store.portableSnapshot()).alerts)
            assertEquals(order, store.settings.first().packageOrder)
            assertEquals(order, PortableSettingsCodec.decode(store.portableSnapshot()).packageOrder)
            val db = NajimDatabase.create(app)
            opened = db
            val customer = CustomerEntity("site-test", "موقع اختبار", "تريم", createdAtEpochMillis = 1)
            val first = PackageEntity("a", "باقة 200", "200", 200, 180, 0x112233, createdAtEpochMillis = 1)
            val second = PackageEntity("b", "باقة 500", "500", 500, 450, 0x334455, createdAtEpochMillis = 1)
            fun snap(pkg: PackageEntity) = PackageSnapshot(pkg.name, pkg.nominalValueMinor, pkg.generalSettlementPriceMinor, pkg.colorArgb)
            db.customerDao().insert(customer)
            db.packageDao().insert(first)
            db.packageDao().insert(second)
            val id = customer.id
            val dao = db.cardMovementDao()
            val ledger = AccountingRepositoryImpl(db)
            val manual = ManualBalanceRepository(db)
            val archive = SiteHistoryRepository(db)
            suspend fun add(pkg: PackageEntity, amount: Long, operation: String) {
                ledger.deliver(DeliveryRequest(operation, id, pkg.id, amount,
                    dao.currentBalance(id, pkg.id), snap(pkg), true))
            }

            add(first, 10, "backup-add-a")
            add(second, 6, "backup-add-b")
            manual.adjust(ManualBalanceRequest("backup-manual-plus", id, first.id, 10, snap(first), 5, 0, true))
            ledger.settle(SettlementRequest("backup-settle", id, SettlementMode.ALL, null,
                listOf(SettlementCountInput(first.id, 15, 12, snap(first)),
                    SettlementCountInput(second.id, 6, 4, snap(second))), 0, 0, confirmed = true))
            val hide = dao.readSiteHistory(id).filter { it.packageId == first.id }
            assertEquals(3, archive.remove(id, SiteHistoryRemoval(first.id,
                hide.map { it.siteDay() }.toSet(), hide.map { it.historyKey() }.toSet())))
            val savedRows = dao.readSiteHistory(id)
            assertEquals(SiteHistoryTotals(6, 2, 900), siteHistoryTotals(savedRows))
            assertEquals(12L, dao.currentBalance(id, first.id))
            assertEquals(4L, dao.currentBalance(id, second.id))
            assertEquals(1440L, db.financialDao().currentDebt(id))
            assertEquals(EncryptedDatabaseSupport.Mode.ENCRYPTED, EncryptedDatabaseSupport(app).inspect().mode)

            val manager = LocalBackupManager(app, db)
            val uri = Uri.fromFile(backupFile)
            // Observe once before the first backup, as the production screens do.
            val reporting = SalesSummaryRepository(db)
            assertEquals(5L, reporting.observeTotals(id, SalesDateRange.ALL).first().soldCards)
            val exported = manager.createBackup(uri, phrase.copyOf())
            assertEquals("NJWBAK01", backupFile.inputStream().use {
                val bytes = ByteArray(8)
                java.io.DataInputStream(it).readFully(bytes)
                String(bytes, Charsets.US_ASCII)
            })
            assertEquals(BackupKind.LEGACY_ENCRYPTED, LegacyBackupAccess.detect(app, uri))
            assertNull(LegacyBackupAccess.savedCredential(app))
            val legacyKey = javax.crypto.KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
                init(android.security.keystore.KeyGenParameterSpec.Builder(legacyAlias,
                    android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build())
            }.generateKey()
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, legacyKey)
            val raw = String(phrase).toByteArray(Charsets.UTF_8)
            val protectedRecord = try { byteArrayOf(1) + cipher.iv + cipher.doFinal(raw) }
                finally { raw.fill(0) }
            val out = legacyRecord.startWrite()
            try { out.write(protectedRecord); legacyRecord.finishWrite(out) }
            catch (failure: Exception) { legacyRecord.failWrite(out); throw failure }
            finally { protectedRecord.fill(0) }
            val recovered = requireNotNull(LegacyBackupAccess.savedCredential(app))
            val preview = try {
                assertTrue(phrase.contentEquals(recovered))
                manager.inspectBackup(uri, recovered)
            } finally { recovered.fill('\u0000') }
            assertEquals(exported, preview)

            // The first backup has finished; a fresh subscription and a reset must
            // still work on the same actual encrypted Room instance.
            assertEquals(5L, reporting.observeTotals(id, SalesDateRange.ALL).first().soldCards)
            reporting.reset(id, true)
            assertEquals(0L, reporting.observeTotals(id, SalesDateRange.ALL).first().soldCards)

            // Make subsequent changes that must disappear when restoring this snapshot.
            add(first, 4, "backup-later-delivery")
            manual.adjust(ManualBalanceRequest("backup-later-minus", id, second.id, 4, snap(second), 0, 1, true))
            val laterRows = dao.readSiteHistory(id)
            archive.remove(id, SiteHistoryRemoval(null, emptySet(), laterRows.map { it.historyKey() }.toSet()))
            assertEquals(SiteHistoryTotals(), siteHistoryTotals(dao.readSiteHistory(id)))
            assertEquals(16L, dao.currentBalance(id, first.id))
            assertEquals(3L, dao.currentBalance(id, second.id))
            assertTrue(runCatching {
                manager.restoreLegacyBackup(uri, "wrong backup phrase 2026".toCharArray(), preview, confirmed = true)
            }.isFailure)
            assertEquals(16L, dao.currentBalance(id, first.id))
            assertTrue(dao.readSiteHistory(id).isEmpty())

            assertTrue(runCatching { manager.restoreLegacyBackup(uri, phrase.copyOf(), preview, confirmed = false) }.isFailure)
            assertEquals(16L, dao.currentBalance(id, first.id))
            val outcome = manager.restoreLegacyBackup(uri, phrase.copyOf(), preview, confirmed = true)
            assertEquals(preview.manifest.backupId, outcome.restoredBackupId)
            assertEquals(preview.manifest.tableCounts, outcome.restoredRecords)
            assertTrue(outcome.restartRequired)
            assertTrue(File(outcome.encryptedRescuePath).isFile)
            assertEquals(EncryptedDatabaseSupport.Mode.ENCRYPTED, EncryptedDatabaseSupport(app).inspect().mode)

            // Restoring a pre-feature/no-baseline dataset must not retain the destination reset.
            assertEquals(5L, reporting.observeTotals(id, SalesDateRange.ALL).first().soldCards)
            reporting.reset(null, true)
            assertEquals(0L, reporting.observeTotals(id, SalesDateRange.ALL).first().soldCards)

            verifyPortableRoundTrip(app, db, manager, store, order, phrase, uri, id, first, second, savedRows)

            // Reopen the actual database to prove persistence, not just cached UI values.
            db.close()
            opened = null
            val restored = NajimDatabase.create(app)
            opened = restored
            val restoredDao = restored.cardMovementDao()
            assertEquals(0L, SalesSummaryRepository(restored).observeTotals(id, SalesDateRange.ALL).first().soldCards)
            assertEquals(5L, SalesSummaryRepository(restored).observeTotals(id, SalesDateRange.ALL, respectReset = false).first().soldCards)
            assertEquals(savedRows, restoredDao.readSiteHistory(id))
            assertEquals(hide, restoredDao.readSiteHistory(id, archived = true))
            assertEquals(12L, restoredDao.currentBalance(id, first.id))
            assertEquals(4L, restoredDao.currentBalance(id, second.id))
            assertEquals(1440L, restored.financialDao().currentDebt(id))
            assertEquals(CardMovementKind.MANUAL_ADJUSTMENT,
                restoredDao.findByOperation("backup-manual-plus").single().kind)
            assertTrue(restoredDao.findByOperation("backup-later-delivery").isEmpty())
            assertTrue(restoredDao.findByOperation("backup-later-minus").isEmpty())
            assertTrue(restored.openHelper.readableDatabase.query("PRAGMA foreign_key_check").use { !it.moveToFirst() })
            AccountingRepositoryImpl(restored).deliver(DeliveryRequest("backup-new-delivery", id,
                first.id, 1, 12, snap(first), true))
            assertEquals(SiteHistoryTotals(7, 2, 900), siteHistoryTotals(restoredDao.readSiteHistory(id)))
            assertEquals(13L, restoredDao.currentBalance(id, first.id))
        } finally {
            opened?.close()
            phrase.fill('\u0000')
            legacyRecord.delete()
            if (legacyStore.containsAlias(legacyAlias)) legacyStore.deleteEntry(legacyAlias)
            backupFile.delete()
            // All paths below were absent before this opt-in, fresh emulator test.
            app.deleteDatabase(EncryptedDatabaseSupport.DATABASE_NAME)
            keyRecord.delete()
            rescueDir.deleteRecursively()
            SettingsStore(app).restorePortable(initialSettings)
        }
    }

    // Separate non-inline suspend stages keep each generated JVM method below its code-size limit.
    // All stages use the same guarded emulator database, same manager and same original test entry.
    private suspend fun verifyPortableRoundTrip(
        app: Context, db: NajimDatabase, manager: LocalBackupManager, store: SettingsStore,
        order: PackageOrder, phrase: CharArray, uri: Uri, id: String,
        first: PackageEntity, second: PackageEntity, savedRows: List<SiteHistoryRow>
    ) {
        val dao = db.cardMovementDao()
        val reporting = SalesSummaryRepository(db)
    // New public workflow: no phrase, no typed confirmation. Preserve the
    // legacy regression above, then exercise the new path on the same fresh database.
    val portable = File.createTempFile("site_portable_", ".njbak", app.cacheDir)
    val damaged = File.createTempFile("site_damaged_", ".njbak", app.cacheDir)
    try {
        val portableUri = Uri.fromFile(portable)
        val portableExport = manager.createBackup(portableUri)
        assertEquals("NJWPORT1", portable.inputStream().use {
            val bytes = ByteArray(8)
            java.io.DataInputStream(it).readFully(bytes)
            String(bytes, Charsets.US_ASCII)
        })
        assertEquals(BackupKind.PORTABLE, LegacyBackupAccess.detect(app, portableUri))
        val portablePreview = manager.inspectBackup(portableUri)
        assertEquals(portableExport, portablePreview)
        assertTrue(runCatching { manager.inspectBackup(uri) }.isFailure)
        store.setPackageOrder(PackageOrder(PackageSortKey.NAME, true))
        deliverAfterBackup(db, id, first, 2, "portable-later-delivery")
        assertEquals(14L, dao.currentBalance(id, first.id))
        assertTrue(runCatching {
            manager.restoreBackup(portableUri, portablePreview, confirmed = false)
        }.isFailure)
        portable.copyTo(damaged, overwrite = true)
        java.io.RandomAccessFile(damaged, "rw").use {
            it.seek(it.length() - 1)
            val byte = it.read()
            it.seek(it.length() - 1)
            it.write(byte xor 1)
        }
        assertTrue(runCatching {
            manager.restoreBackup(Uri.fromFile(damaged), portablePreview, confirmed = true)
        }.isFailure)
        assertEquals(14L, dao.currentBalance(id, first.id))
        val portableOutcome = manager.restoreBackup(portableUri, portablePreview, confirmed = true)
        assertEquals(portablePreview.manifest.backupId, portableOutcome.restoredBackupId)
        assertEquals(order, store.settings.first().packageOrder)
        assertEquals(12L, dao.currentBalance(id, first.id))
        assertEquals(4L, dao.currentBalance(id, second.id))
        assertEquals(1440L, db.financialDao().currentDebt(id))
        assertEquals(savedRows, dao.readSiteHistory(id))
        assertEquals(0L, reporting.observeTotals(id, SalesDateRange.ALL).first().soldCards)
        assertEquals(5L, reporting.observeTotals(id, SalesDateRange.ALL, respectReset = false).first().soldCards)
        assertEquals("NJR3", File(portableOutcome.encryptedRescuePath).inputStream().use {
            val bytes = ByteArray(4)
            java.io.DataInputStream(it).readFully(bytes)
            String(bytes, Charsets.US_ASCII)
        })
        assertEquals(EncryptedDatabaseSupport.Mode.ENCRYPTED, EncryptedDatabaseSupport(app).inspect().mode)

        verifyProtectedRoundTrip(app, db, manager, store, order, phrase, id, first, portable, damaged)
    } finally {
        portable.delete()
        damaged.delete()
    }
    }

    private suspend fun verifyProtectedRoundTrip(
        app: Context, db: NajimDatabase, manager: LocalBackupManager, store: SettingsStore,
        order: PackageOrder, phrase: CharArray, id: String, first: PackageEntity,
        portable: File, damaged: File
    ) {
        val dao = db.cardMovementDao()
        val reporting = SalesSummaryRepository(db)
        val portableUri = Uri.fromFile(portable)
        // Production protected manual path, using the existing ledger and restore test.
        val secret = phrase.copyOf()
        try {
            val protectedExport = manager.createProtectedBackup(portableUri, secret)
            assertEquals(BackupKind.PROTECTED, LegacyBackupAccess.detect(app, portableUri))
            assertTrue(runCatching { manager.inspectBackup(portableUri) }.isFailure)
            val protectedPreview = manager.inspectBackup(portableUri, secret)
            assertEquals(protectedExport, protectedPreview)
            deliverAfterBackup(db, id, first, 3, "protected-later-delivery")
            store.setPackageOrder(PackageOrder(PackageSortKey.ADDED_DATE, true))
            val wrong = "incorrect backup password".toCharArray()
            try {
                assertTrue(runCatching {
                    manager.restoreLegacyBackup(portableUri, wrong, protectedPreview, confirmed = true)
                }.isFailure)
            } finally { wrong.fill('\u0000') }
            portable.copyTo(damaged, overwrite = true)
            java.io.RandomAccessFile(damaged, "rw").use {
                it.seek(it.length() - 1)
                val byte = it.read()
                it.seek(it.length() - 1)
                it.write(byte xor 1)
            }
            assertTrue(runCatching {
                manager.restoreLegacyBackup(Uri.fromFile(damaged), secret, protectedPreview, confirmed = true)
            }.isFailure)
            assertEquals(15L, dao.currentBalance(id, first.id))
            assertEquals(PackageOrder(PackageSortKey.ADDED_DATE, true), store.settings.first().packageOrder)
            val restoredProtected = manager.restoreLegacyBackup(portableUri, secret, protectedPreview, confirmed = true)
            assertEquals(protectedPreview.manifest.backupId, restoredProtected.restoredBackupId)
            assertEquals(12L, dao.currentBalance(id, first.id))
            assertEquals(order, store.settings.first().packageOrder)
            assertEquals(0L, reporting.observeTotals(id, SalesDateRange.ALL).first().soldCards)
            assertEquals(5L, reporting.observeReports(id, SalesDateRange.ALL, java.time.LocalDate.now(reportingZone)).first().sold)
        } finally { secret.fill('\u0000') }
    }

    private suspend fun deliverAfterBackup(db: NajimDatabase, id: String, pkg: PackageEntity, amount: Long, operation: String) {
        val snapshot = PackageSnapshot(pkg.name, pkg.nominalValueMinor, pkg.generalSettlementPriceMinor, pkg.colorArgb)
        AccountingRepositoryImpl(db).deliver(DeliveryRequest(operation, id, pkg.id, amount,
            db.cardMovementDao().currentBalance(id, pkg.id), snapshot, true))
    }
}
