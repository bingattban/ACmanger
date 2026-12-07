package com.najimwifi.app.backup

import android.content.Context
import android.content.pm.PackageManager
import java.security.MessageDigest

/** Public SHA-1 fingerprint of the certificate signing this *installed* APK. No private keys. */
object DriveSigningFingerprint {
    @Suppress("DEPRECATION")
    fun installedAppSha1(context: Context): String? = runCatching {
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName, PackageManager.GET_SIGNING_CERTIFICATES
        )
        val signer = packageInfo.signingInfo?.apkContentsSigners?.firstOrNull()
            ?: return@runCatching null
        val bytes = MessageDigest.getInstance("SHA-1").digest(signer.toByteArray())
        bytes.joinToString(":") { "%02X".format(it.toInt() and 0xFF) }
    }.getOrNull()
}
