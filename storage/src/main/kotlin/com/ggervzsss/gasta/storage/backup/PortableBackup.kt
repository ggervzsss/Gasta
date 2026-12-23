package com.ggervzsss.gasta.storage.backup

import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.SecureRandom
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Portable file for a separately versioned ledger snapshot.
 *
 * V2 contains the magic, version, length, SHA-256 checksum and compressed snapshot.
 * The checksum detects accidental corruption only. Anyone with the file can read it.
 * V1 uses a fixed big-endian header, authenticated as GCM associated data:
 * GASTABK | version (1 byte) | payload length (4) | salt (16) | nonce (12).
 * The encrypted payload and 16-byte GCM tag follow immediately. There are no
 * file-supplied algorithm names, work factors, or unauthenticated metadata.
 *
 * Run off the UI thread. Callers own and clear the plaintext and passphrase.
 */
object PortableBackup {
    const val MIN_PASSPHRASE_LENGTH = 12
    const val MAX_PASSPHRASE_LENGTH = 256
    const val MAX_SNAPSHOT_BYTES = 16 * 1024 * 1024

    private val magic = "GASTABK".toByteArray(Charsets.US_ASCII)
    private const val ENCRYPTED: Byte = 1
    private const val PORTABLE: Byte = 2
    private const val PREFIX = 12
    private const val PORTABLE_HEADER = PREFIX + 32
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val TAG_BYTES = 16
    private const val HEADER_BYTES = 8 + 4 + SALT_BYTES + NONCE_BYTES
    private const val ITERATIONS = 600_000
    const val MAX_FILE_BYTES = HEADER_BYTES + MAX_SNAPSHOT_BYTES + TAG_BYTES

    private val random = SecureRandom()

    fun encrypted(file: ByteArray): Boolean {
        if (file.size != fileLength(file)) throw BackupFileException(BackupFileException.Reason.Damaged, "Incorrect file size.")
        return file[magic.size] == ENCRYPTED
    }

    fun portable(snapshot: ByteArray): ByteArray {
        require(snapshot.size in 1..MAX_SNAPSHOT_BYTES)
        return ByteBuffer.allocate(PORTABLE_HEADER + snapshot.size)
            .put(magic).put(PORTABLE).putInt(snapshot.size)
            .put(MessageDigest.getInstance("SHA-256").digest(snapshot)).put(snapshot).array()
    }

    fun seal(snapshot: ByteArray, passphrase: CharArray): ByteArray {
        require(snapshot.size in 1..MAX_SNAPSHOT_BYTES) {
            "The backup must contain a snapshot of at most 16 MiB."
        }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val file = ByteArray(HEADER_BYTES + snapshot.size + TAG_BYTES)
        ByteBuffer.wrap(file).put(magic).put(ENCRYPTED).putInt(snapshot.size).put(salt).put(nonce)
        val cipher = initCipher(Cipher.ENCRYPT_MODE, passphrase, salt, nonce, file)
        val written = cipher.doFinal(snapshot, 0, snapshot.size, file, HEADER_BYTES)
        check(written == snapshot.size + TAG_BYTES) { "Could not finish encrypting the backup." }
        return file
    }

    /** Read one bounded file from a document provider. The caller closes [input]. */
    fun read(input: InputStream): ByteArray {
        val stream = DataInputStream(input)
        try {
            val header = ByteArray(PREFIX)
            stream.readFully(header)
            val file = header.copyOf(fileLength(header))
            stream.readFully(file, PREFIX, file.size - PREFIX)
            if (stream.read() != -1) throw BackupFileException(BackupFileException.Reason.Damaged, "The backup has unexpected trailing data.")
            return file
        } catch (_: EOFException) {
            throw BackupFileException(BackupFileException.Reason.Damaged, "The backup is incomplete.")
        }
    }

    fun open(file: ByteArray, passphrase: CharArray? = null): ByteArray {
        if (!encrypted(file)) {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(file, PORTABLE_HEADER, file.size - PORTABLE_HEADER)
            if (!digest.digest().contentEquals(file.copyOfRange(PREFIX, PORTABLE_HEADER))) {
                throw BackupFileException(BackupFileException.Reason.Damaged, "Backup checksum mismatch.")
            }
            return file.copyOfRange(PORTABLE_HEADER, file.size)
        }
        if (passphrase == null || runCatching { validatePassphrase(passphrase) }.isFailure) {
            throw BackupFileException(BackupFileException.Reason.Unlock, "This copy needs its original password.")
        }
        val salt = ByteArray(SALT_BYTES)
        val nonce = ByteArray(NONCE_BYTES)
        ByteBuffer.wrap(file, HEADER_BYTES - SALT_BYTES - NONCE_BYTES, SALT_BYTES + NONCE_BYTES)
            .get(salt).get(nonce)
        val cipher = initCipher(Cipher.DECRYPT_MODE, passphrase, salt, nonce, file)
        return try {
            cipher.doFinal(file, HEADER_BYTES, file.size - HEADER_BYTES)
        } catch (_: BadPaddingException) {
            // Includes AEADBadTagException. Do not expose provider-specific details.
            throw BackupFileException(BackupFileException.Reason.Unlock, "Check the backup passphrase or try another copy of the file.")
        }
    }

    private fun fileLength(header: ByteArray): Int {
        if (header.size < PREFIX || magic.indices.any { header[it] != magic[it] }) {
            throw BackupFileException(BackupFileException.Reason.WrongFile, "Choose a Gasta backup file.")
        }
        val overhead = when (header[magic.size]) {
            ENCRYPTED -> HEADER_BYTES + TAG_BYTES
            PORTABLE -> PORTABLE_HEADER
            else -> throw BackupFileException(BackupFileException.Reason.Incompatible, "Unsupported Gasta backup version.")
        }
        val length = ByteBuffer.wrap(header).getInt(magic.size + 1)
        if (length !in 1..MAX_SNAPSHOT_BYTES) throw BackupFileException(BackupFileException.Reason.Damaged, "Invalid backup payload size.")
        return overhead + length
    }

    private fun initCipher(
        mode: Int,
        passphrase: CharArray,
        salt: ByteArray,
        nonce: ByteArray,
        file: ByteArray,
    ): Cipher {
        val spec = passwordSpec(passphrase, salt)
        val keyBytes = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        try {
            return Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(TAG_BYTES * 8, nonce))
                updateAAD(file, 0, HEADER_BYTES)
            }
        } finally {
            keyBytes.fill(0)
        }
    }

    fun validatePassphrase(passphrase: CharArray) {
        require(passphrase.size <= 2 * MAX_PASSPHRASE_LENGTH &&
            Character.codePointCount(passphrase, 0, passphrase.size) in
                MIN_PASSPHRASE_LENGTH..MAX_PASSPHRASE_LENGTH &&
            passphrase.any { !it.isWhitespace() }
        ) { "Enter a backup passphrase of 12 to 256 characters." }
        require(Charsets.UTF_8.newEncoder().canEncode(CharBuffer.wrap(passphrase))) {
            "The passphrase contains an incomplete character."
        }
    }

    // Give PBEKeySpec only ASCII so the provider's password character encoding
    // cannot change the derived key. V1 uses standard padded Base64 of the exact
    // UTF-8 input, preserving spaces and combining marks without normalization.
    private fun passwordSpec(passphrase: CharArray, salt: ByteArray): PBEKeySpec {
        validatePassphrase(passphrase)
        val utf8 = ByteArray(3 * passphrase.size)
        val buffer = ByteBuffer.wrap(utf8)
        val encoder = Charsets.UTF_8.newEncoder()
        try {
            check(encoder.encode(CharBuffer.wrap(passphrase), buffer, true).isUnderflow)
            check(encoder.flush(buffer).isUnderflow)
            buffer.flip()
            val ascii = Base64.getEncoder().encode(buffer)
            val chars = CharArray(ascii.remaining()) { ascii.get(it).toInt().toChar() }
            try {
                return PBEKeySpec(chars, salt, ITERATIONS, 256)
            } finally {
                chars.fill('\u0000')
                while (ascii.hasRemaining()) ascii.put(0)
            }
        } finally {
            utf8.fill(0)
        }
    }
}
