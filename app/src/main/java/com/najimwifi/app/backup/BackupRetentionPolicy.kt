package com.najimwifi.app.backup

/** Destructive Drive cleanup is opt-in, independent of scheduling. */
internal object BackupRetentionPolicy {
    private val previousName = Regex("Najim_[0-9]{8}_[0-9]{6}_[a-f0-9]{8}\\.njbak")
    private val portableName = Regex("Najim_[0-9]{8}_[0-9]{6}_[a-f0-9]{8}_portable\\.njbak")

    fun mayDeleteOldVersions(jobEnabled: Boolean, ownerConsent: Boolean): Boolean =
        jobEnabled && ownerConsent

    /** Cleanup consent belongs to one explicitly selected account, never a default account. */
    fun isConsentForAccount(consentAccount: String?, account: String?): Boolean =
        !account.isNullOrBlank() && consentAccount == account

    private val protectedName = Regex("Najim_[0-9]{8}_[0-9]{6}_[a-f0-9]{8}_protected\\.njbak")

    fun isMarkedProtected(name: String): Boolean = protectedName.matches(name)
    fun isMarkedPortable(name: String): Boolean = portableName.matches(name)
    fun isBackupName(name: String): Boolean = previousName.matches(name) || isMarkedPortable(name) || isMarkedProtected(name)

    /**
     * Unmarked names may hold encrypted legacy backups or early portable exports.
     * Never consider them eligible for automatic deletion. Sort marked backups
     * independently so protected files do not reduce the requested retention.
     */
    fun cleanupCandidates(versions: List<DriveBackupVersion>, keep: Int): List<DriveBackupVersion> {
        require(keep in 2..20)
        return versions.filter { isMarkedPortable(it.name) }
            .sortedWith(compareByDescending<DriveBackupVersion> { it.createdTime }.thenBy { it.id })
            .drop(keep)
    }
}
