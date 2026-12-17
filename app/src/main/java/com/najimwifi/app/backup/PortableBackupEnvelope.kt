package com.najimwifi.app.backup

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/**
 * Passwordless portable format. SHA-256 detects corruption, not malicious
 * authorship. The file is NOT confidential; do not present it as encrypted.
 * The existing manifest and database validator remain mandatory.
 */
internal object PortableBackupEnvelope {
    private val MAGIC = "NJWPORT1".toByteArray(Charsets.US_ASCII)
    private const val LIMIT = 544L * 1024 * 1024

    fun write(output: OutputStream, folder: File, body: (OutputStream) -> Unit) {
        require(folder.isDirectory || folder.mkdirs())
        val payload = File.createTempFile("portable_write_", ".tmp", folder)
        try {
            payload.outputStream().use(body)
            require(payload.length() in 1..LIMIT) { "حجم النسخة غير صالح" }
            val digest = MessageDigest.getInstance("SHA-256")
            payload.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            val data = DataOutputStream(output)
            data.write(MAGIC)
            data.writeLong(payload.length())
            data.write(digest.digest())
            payload.inputStream().use { it.copyTo(data, 64 * 1024) }
            data.flush()
        } finally { payload.delete() }
    }

    fun <T> read(source: InputStream, folder: File, body: (InputStream) -> T): T {
        require(folder.isDirectory || folder.mkdirs())
        val data = DataInputStream(source)
        val magic = ByteArray(MAGIC.size)
        data.readFully(magic)
        require(magic.contentEquals(MAGIC)) {
            if (String(magic, Charsets.US_ASCII) == "NJWBAK01")
                "هذه نسخة قديمة مشفرة غير متوافقة مع الاستعادة المباشرة. صدّر نسخة جديدة من الجهاز الأصلي بعد تحديث التطبيق."
            else if (String(magic, Charsets.US_ASCII) == "NJWBAK02")
                "هذه نسخة محمية؛ أدخل كلمة مرور النسخة."
            else "صيغة النسخة غير مدعومة"
        }
        val size = data.readLong()
        require(size in 1..LIMIT) { "حجم النسخة غير صالح" }
        val expected = ByteArray(32)
        data.readFully(expected)
        val payload = File.createTempFile("portable_read_", ".tmp", folder)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            payload.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var left = size
                while (left > 0) {
                    val n = data.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                    require(n > 0) { "ملف النسخة ناقص أو تالف" }
                    digest.update(buffer, 0, n)
                    output.write(buffer, 0, n)
                    left -= n
                }
            }
            require(data.read() == -1 && MessageDigest.isEqual(expected, digest.digest())) {
                "فشل التحقق من سلامة النسخة؛ الملف تالف أو غير مكتمل"
            }
            return payload.inputStream().use(body)
        } finally { payload.delete() }
    }
}
