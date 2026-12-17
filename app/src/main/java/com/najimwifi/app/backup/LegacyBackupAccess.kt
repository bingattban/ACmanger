package com.najimwifi.app.backup

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class BackupKind { PORTABLE, LEGACY_ENCRYPTED, PROTECTED }

internal object LegacyBackupAccess {
    internal fun detect(input: InputStream): BackupKind {
        val magic = ByteArray(8)
        DataInputStream(input).readFully(magic)
        return when (String(magic, Charsets.US_ASCII)) {
            "NJWPORT1" -> BackupKind.PORTABLE
            "NJWBAK01" -> BackupKind.LEGACY_ENCRYPTED
            "NJWBAK02" -> BackupKind.PROTECTED
            else -> error("صيغة النسخة الاحتياطية غير مدعومة")
        }
    }

    suspend fun detect(context: Context, source: Uri): BackupKind = withContext(Dispatchers.IO) {
        val stream = context.contentResolver.openInputStream(source)
            ?: error("تعذر فتح النسخة الاحتياطية")
        stream.use { detect(it) }
    }

    // Read only a credential created by the previous scheduler on this device.
    // Never create, upload, log or persist a new recovery phrase.
    suspend fun savedCredential(context: Context): CharArray? = withContext(Dispatchers.IO) {
        val record = AtomicFile(File(context.noBackupFilesDir, "najim_scheduled_backup_phrase_v1.bin"))
        try {
            val bytes = record.openRead().use { input ->
                val bounded = ByteArray(1054)
                var used = 0
                while (used < bounded.size) {
                    val n = input.read(bounded, used, bounded.size - used)
                    if (n < 0) break
                    used += n
                }
                require(used in 30..1053 && input.read() == -1)
                bounded.copyOf(used)
            }
            require(bytes[0].toInt() == 1)
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val key = store.getKey("najim_scheduled_backup_phrase_v1", null) as? SecretKey
                ?: return@withContext null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes.copyOfRange(1, 13)))
            val raw = cipher.doFinal(bytes.copyOfRange(13, bytes.size))
            try {
                val chars = String(raw, Charsets.UTF_8).toCharArray()
                if (chars.size in 12..256) chars else { chars.fill('\u0000'); null }
            } finally { raw.fill(0); bytes.fill(0) }
        } catch (_: Exception) {
            null
        }
    }
}
