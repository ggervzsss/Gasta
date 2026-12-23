package com.ggervzsss.gasta.storage.backup

import java.io.ByteArrayInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PortableBackupTest {
    // Synthetic Unicode interop vector created independently with Node/OpenSSL.
    // Includes a combining accent, a surrogate pair, and an embedded NUL.
    private val sampleInput = "abc₱ñ e\u0301🪙\u0000 xyz".toCharArray()
    private val samplePayload = "Gasta 测试 ₱0.01".toByteArray()
    private val sampleFile = Base64.getDecoder().decode(
        "R0FTVEFCSwEAAAAUAAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGyAbwC9IT+VpSpUxP8BvOA0Wy+JBauCVbmNcsSB5nMTjtP2KoA=="
    )

    @Test fun portableNeedsNoSecretButRejectsCorruptionTruncationAndTrailingData() {
        val file = PortableBackup.portable(samplePayload)
        assertFalse(PortableBackup.encrypted(file))
        assertTrue(PortableBackup.encrypted(sampleFile))
        assertArrayEquals(samplePayload, PortableBackup.open(PortableBackup.read(file.inputStream())))
        for (index in listOf(12, 43, 44, file.lastIndex)) {
            val changed = file.copyOf()
            changed[index] = (changed[index].toInt() xor 1).toByte()
            assertThrows(IOException::class.java) { PortableBackup.open(changed) }
        }
        for (bad in listOf(file + 0, file.copyOf(file.lastIndex))) {
            assertThrows(IOException::class.java) { PortableBackup.read(bad.inputStream()) }
        }
        assertThrows(IOException::class.java) { PortableBackup.open(sampleFile) }
    }

    @Test fun v1RemainsReadableAcrossImplementations() {
        assertArrayEquals(samplePayload, PortableBackup.open(sampleFile, sampleInput))
    }

    @Test fun twoExportsHaveIndependentSaltsAndNoncesAndCanBeOpenedWithOnlyThePassphrase() {
        val snapshot = ByteArray(131_079) { it.toByte() }
        val expected = snapshot.copyOf()
        val passphrase = sampleInput.copyOf()
        val first = PortableBackup.seal(snapshot, passphrase)
        val second = PortableBackup.seal(snapshot, passphrase)
        assertArrayEquals(expected, snapshot)
        assertArrayEquals(sampleInput, passphrase)
        assertFalse(first.sliceArray(12..27).contentEquals(second.sliceArray(12..27)))
        assertFalse(first.sliceArray(28..39).contentEquals(second.sliceArray(28..39)))
        assertFalse(first.sliceArray(40 until 40 + expected.size).contentEquals(expected))
        assertArrayEquals(expected, PortableBackup.open(first, sampleInput))
        assertArrayEquals(expected, PortableBackup.open(second, sampleInput))
    }

    @Test fun authenticationRejectsWrongPassphraseSaltNoncePayloadAndTag() {
        val wrong = sampleInput.copyOf().apply { this[lastIndex] = 'A' }
        val incorrect = assertThrows(IOException::class.java) {
            PortableBackup.open(sampleFile, wrong)
        }
        for (index in listOf(12, 28, 40, sampleFile.lastIndex)) {
            val changed = sampleFile.copyOf()
            changed[index] = (changed[index].toInt() xor 1).toByte()
            val damaged = assertThrows(IOException::class.java) {
                PortableBackup.open(changed, sampleInput)
            }
            assertTrue(incorrect.message == damaged.message)
        }
    }

    @Test fun malformedInputIsRejectedBeforeExpensiveWorkOrUnboundedAllocation() {
        fun reject(file: ByteArray) {
            assertThrows(IOException::class.java) { PortableBackup.read(file.inputStream()) }
            assertThrows(IOException::class.java) { PortableBackup.open(file, sampleInput) }
        }
        for (end in sampleFile.indices) reject(sampleFile.copyOf(end))
        reject(sampleFile + 0)
        reject(sampleFile.copyOf().apply { this[0] = 0 })
        reject(sampleFile.copyOf().apply { this[7] = 2 })
        for (size in listOf(Int.MIN_VALUE, -1, 0, 1, PortableBackup.MAX_SNAPSHOT_BYTES + 1, Int.MAX_VALUE)) {
            reject(sampleFile.copyOf().apply { ByteBuffer.wrap(this).putInt(8, size) })
        }
    }

    @Test fun shortReadsWorkAndProviderFailureCannotProducePartialBackup() {
        val tinyReads = object : ByteArrayInputStream(sampleFile) {
            override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(len, 3))
        }
        assertArrayEquals(sampleFile, PortableBackup.read(tinyReads))
        val failed = object : ByteArrayInputStream(sampleFile) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= 47) throw IOException("Disconnected")
                return super.read(b, off, minOf(len, 47 - pos))
            }
        }
        assertThrows(IOException::class.java) { PortableBackup.read(failed) }
    }

    @Test fun invalidCredentialsAndInvalidSnapshotSizesAreRejectedAtExport() {
        val bad = listOf("", "x".repeat(11), " ".repeat(12), "x".repeat(257), "x".repeat(12) + '\uD800')
        for (input in bad) {
            assertThrows(IllegalArgumentException::class.java) {
                PortableBackup.seal(samplePayload, input.toCharArray())
            }
        }
        PortableBackup.validatePassphrase("🪙".repeat(12).toCharArray())
        PortableBackup.validatePassphrase("🪙".repeat(256).toCharArray())
        for (size in listOf(0, PortableBackup.MAX_SNAPSHOT_BYTES + 1)) {
            assertThrows(IllegalArgumentException::class.java) {
                PortableBackup.seal(ByteArray(size), sampleInput)
            }
        }
    }

    @Test fun largestAllowedSnapshotRoundTrips() {
        val max = ByteArray(PortableBackup.MAX_SNAPSHOT_BYTES).apply { this[lastIndex] = 42 }
        val export = PortableBackup.seal(max, sampleInput)
        assertTrue(export.size == PortableBackup.MAX_FILE_BYTES)
        assertArrayEquals(max, PortableBackup.open(PortableBackup.read(export.inputStream()), sampleInput))
    }
}
