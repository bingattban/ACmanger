package com.najimwifi.app.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PortableBackupEnvelopeTest {
    @get:Rule val folder = TemporaryFolder()

    private val content = ByteArray(150_000) { (it % 251).toByte() }
    private fun archive(): ByteArray = ByteArrayOutputStream().also { out ->
        PortableBackupEnvelope.write(out, folder.root) { it.write(content) }
    }.toByteArray()

    private fun read(bytes: ByteArray): ByteArray =
        PortableBackupEnvelope.read(ByteArrayInputStream(bytes), folder.root) { it.readBytes() }

    @Test fun roundTripWithoutSecret() {
        assertArrayEquals(content, read(archive()))
        assertTrue(folder.root.listFiles().orEmpty().isEmpty())
    }

    @Test fun rejectCorruptionTruncationTrailingBytesAndOldFormat() {
        val good = archive()
        val changed = good.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }
        for (bad in listOf(changed, good.copyOf(good.size - 1), good + byteArrayOf(0),
            "NJWBAK01".toByteArray(Charsets.US_ASCII))) {
            assertTrue(runCatching { read(bad) }.isFailure)
            assertTrue(folder.root.listFiles().orEmpty().isEmpty())
        }
    }

    @Test fun detectBothFormatsWithoutGuessingOrDecrypting() {
        assertEquals(BackupKind.PORTABLE, LegacyBackupAccess.detect(ByteArrayInputStream(archive())))
        assertEquals(BackupKind.LEGACY_ENCRYPTED, LegacyBackupAccess.detect(ByteArrayInputStream("NJWBAK01".toByteArray())))
        assertEquals(BackupKind.PROTECTED, LegacyBackupAccess.detect(ByteArrayInputStream("NJWBAK02".toByteArray())))
        assertTrue(runCatching { LegacyBackupAccess.detect(ByteArrayInputStream("invalid!".toByteArray())) }.isFailure)
        assertTrue(runCatching { LegacyBackupAccess.detect(ByteArrayInputStream(byteArrayOf(1))) }.isFailure)
    }
}
