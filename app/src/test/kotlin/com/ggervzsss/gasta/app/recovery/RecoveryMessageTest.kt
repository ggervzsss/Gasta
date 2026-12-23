package com.ggervzsss.gasta.app.recovery

import com.ggervzsss.gasta.storage.backup.PortableBackup
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class RecoveryMessageTest {
    @Test fun neverExposeProviderDetailsOrDistinguishTamperingFromWrongCredentials() {
        val passphrase = "fixture only 12345".toCharArray()
        val file = PortableBackup.seal(byteArrayOf(1,2,3), passphrase)
        fun message(bytes: ByteArray, key: CharArray = passphrase): String {
            val error = assertThrows(IOException::class.java) { PortableBackup.open(bytes, key) }
            return recoveryMessage(error)
        }
        val wrong = message(file, "wrong fixture key".toCharArray())
        assertTrue(wrong.contains("unlock"))
        assertEquals(wrong, message(file.clone().apply { this[lastIndex] = (this[lastIndex] + 1).toByte() }))
        assertTrue(message(file.copyOf(file.size - 1)).contains("damaged"))
        assertTrue(message(file.clone().apply { this[7] = 35 }).contains("version"))
        assertTrue(message(ByteArray(file.size)).contains(".gasta"))
        assertTrue(recoveryMessage(SecurityException("private-folder")).contains("Access"))
        assertFalse(recoveryMessage(IOException("private-folder")).contains("private-folder"))
    }
}
