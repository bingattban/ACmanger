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

    @Test fun cleanupConsentNeverTransfersToAnotherAccount() {
        val first = "first@example.invalid"
        val second = "second@example.invalid"
        assertTrue(BackupRetentionPolicy.isConsentForAccount(first, first))
        assertFalse(BackupRetentionPolicy.isConsentForAccount(first, second))
        assertFalse(BackupRetentionPolicy.isConsentForAccount(first, null))
        assertFalse(BackupRetentionPolicy.isConsentForAccount(null, first))
        assertFalse(BackupRetentionPolicy.isConsentForAccount(null, null))
        assertFalse(BackupRetentionPolicy.isConsentForAccount("", ""))
        assertFalse(BackupRetentionPolicy.isConsentForAccount(" ", " "))
    }

    @Test fun accountChangeRequiresFreshConsentEvenIfPreviousAccountWasApproved() {
        val previous = "old@example.invalid"
        val next = "new@example.invalid"
        assertFalse(BackupRetentionPolicy.isConsentForAccount(previous, next))
        assertFalse(BackupRetentionPolicy.isConsentForAccount(null, next))
        assertTrue(BackupRetentionPolicy.isConsentForAccount(next, next))
    }

    private fun version(day: Int, marked: Boolean, suffix: String = "abcdef01"): DriveBackupVersion {
        val date = day.toString().padStart(2, '0')
        val name = "Najim_202612${date}_010000_${suffix}" + if (marked) "_portable.njbak" else ".njbak"
        return DriveBackupVersion("id-${day}-${marked}-${suffix}", name, 100, "2026-12-${date}T01:00:00Z")
    }

    @Test fun oldAndUnmarkedArchivesAreListedButNeverCleanupCandidates() {
        val previous = listOf(version(1, false), version(2, false), version(8, false))
        val portable = listOf(version(3, true), version(4, true), version(5, true), version(6, true))
        val protected = version(9, true).let { it.copy(name = it.name.replace("_portable", "_protected")) }
        assertTrue(BackupRetentionPolicy.isMarkedProtected(protected.name))
        assertFalse(BackupRetentionPolicy.isMarkedPortable(protected.name))
        val mixed = (previous + portable + protected).reversed()
        assertTrue(mixed.all { BackupRetentionPolicy.isBackupName(it.name) })
        assertTrue(previous.none { BackupRetentionPolicy.isMarkedPortable(it.name) })
        assertEquals(listOf(portable[1], portable[0]), BackupRetentionPolicy.cleanupCandidates(mixed, 2))
        assertTrue(BackupRetentionPolicy.cleanupCandidates(previous, 2).isEmpty())
        assertTrue(BackupRetentionPolicy.cleanupCandidates(mixed, 5).isEmpty())
        assertFalse(BackupRetentionPolicy.isBackupName("other_portable.njbak"))
    }
}
