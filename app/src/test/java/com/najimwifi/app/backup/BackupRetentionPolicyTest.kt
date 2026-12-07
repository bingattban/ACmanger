package com.najimwifi.app.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupRetentionPolicyTest {
    @Test fun noCleanupWithoutExplicitConsent() {
        assertFalse(BackupRetentionPolicy.mayDeleteOldVersions(true, false))
        assertFalse(BackupRetentionPolicy.mayDeleteOldVersions(false, false))
    }

    @Test fun evenPriorConsentDoesNotDeleteForDisabledJob() {
        assertFalse(BackupRetentionPolicy.mayDeleteOldVersions(false, true))
    }

    @Test fun authorizedActiveScheduleCanApplyRetention() {
        assertTrue(BackupRetentionPolicy.mayDeleteOldVersions(true, true))
    }

    private fun version(day: Int, marked: Boolean, suffix: String = "abcdef01"): DriveBackupVersion {
        val date = day.toString().padStart(2, '0')
        val name = "Najim_202612${date}_010000_${suffix}" + if (marked) "_portable.njbak" else ".njbak"
        return DriveBackupVersion("id-${day}-${marked}-${suffix}", name, 100, "2026-12-${date}T01:00:00Z")
    }

    @Test fun oldAndUnmarkedArchivesAreListedButNeverCleanupCandidates() {
        val previous = listOf(version(1, false), version(2, false), version(8, false))
        val portable = listOf(version(3, true), version(4, true), version(5, true), version(6, true))
        val mixed = (previous + portable).reversed()
        assertTrue(mixed.all { BackupRetentionPolicy.isBackupName(it.name) })
        assertTrue(previous.none { BackupRetentionPolicy.isMarkedPortable(it.name) })
        assertEquals(listOf(portable[1], portable[0]), BackupRetentionPolicy.cleanupCandidates(mixed, 2))
        assertTrue(BackupRetentionPolicy.cleanupCandidates(previous, 2).isEmpty())
        assertTrue(BackupRetentionPolicy.cleanupCandidates(mixed, 5).isEmpty())
        assertFalse(BackupRetentionPolicy.isBackupName("other_portable.njbak"))
    }
}
