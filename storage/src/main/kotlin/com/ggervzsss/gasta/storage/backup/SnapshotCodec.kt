package com.ggervzsss.gasta.storage.backup

import com.ggervzsss.gasta.ledger.Cursor
import com.ggervzsss.gasta.ledger.Journal
import com.ggervzsss.gasta.ledger.Record
import com.ggervzsss.gasta.ledger.StarterCatalog
import com.ggervzsss.gasta.storage.IntentRow
import com.ggervzsss.gasta.storage.MAX_RECORD_BYTES
import com.ggervzsss.gasta.storage.codec
import com.ggervzsss.gasta.storage.record
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.time.Instant
import java.util.zip.DeflaterOutputStream
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.encodeToStream

internal class StagedSnapshot(val exportedAt: Long, val journal: Journal)

/** V1 framed the entire position. V2 and V3 imply a starter. V4 stores it explicitly. */
internal object SnapshotCodec {
    private const val VERSION = 5
    private const val MAX_RECORDS = 100_000L
    private const val MAX_EXPANDED = 64 * 1024 * 1024

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private fun checksum(cursor: Cursor): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        DigestOutputStream(OutputStream.nullOutputStream(), digest).use { codec.encodeToStream(cursor, it) }
        return digest.digest()
    }

    private fun checkCapacity(fits: Boolean) {
        if (!fits) throw BackupFileException(BackupFileException.Reason.Capacity, "Backup capacity exceeded.")
    }

    suspend fun encode(
        expected: Cursor,
        exportedAt: Long,
        batchAfter: suspend (Long) -> List<IntentRow>,
    ): ByteArray {
        checkCapacity(expected.revision in 0..MAX_RECORDS)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(DeflaterOutputStream(bytes)).use { out ->
            // V5 excludes retired accruals. Keep V4 for unaffected ledgers.
            out.writeInt(if (expected.position.accounts.values.any { it.interest != null }) VERSION else 4)
            out.writeLong(exportedAt)
            fun writeFrame(json: String) {
                val data = json.encodeToByteArray(throwOnInvalidSequence = true)
                checkCapacity(data.size in 1..MAX_RECORD_BYTES && out.size() + 4 + data.size <= MAX_EXPANDED)
                out.writeInt(data.size)
                out.write(data)
                checkCapacity(bytes.size() <= PortableBackup.MAX_SNAPSHOT_BYTES)
            }
            out.writeLong(expected.revision)
            out.write(checksum(expected))
            writeFrame(codec.encodeToString(expected.generation))
            writeFrame(codec.encodeToString(expected.starter))
            var revision = 0L
            while (revision < expected.revision) {
                currentCoroutineContext().ensureActive()
                val batch = batchAfter(revision)
                check(batch.isNotEmpty()) { "Part of the journal is missing." }
                for (row in batch) {
                    val command = row.record().command
                    check(row.id == command.id && row.revision == revision + 1 &&
                        command.revision == revision && revision < expected.revision) {
                        "The journal revisions do not match."
                    }
                    // Staging verifies these exact bytes against the canonical record.
                    writeFrame(row.payload)
                    revision++
                }
            }
        }
        checkCapacity(bytes.size() <= PortableBackup.MAX_SNAPSHOT_BYTES)
        return bytes.toByteArray()
    }

    /** A rejected import cannot surface parser exceptions containing ledger data. */
    suspend fun stage(compressed: ByteArray, now: Instant): StagedSnapshot {
        val inflater = Inflater()
        try {
            require(compressed.size in 1..PortableBackup.MAX_SNAPSHOT_BYTES)
            val source = InflaterInputStream(compressed.inputStream(), inflater)
            DataInputStream(source).use { input ->
                val version = input.readInt()
                if (version !in 1..VERSION) throw UnknownVersion()
                val exportedAt = input.readLong()
                require(exportedAt <= now.toEpochMilli())
                val frames = Frames(input, version)
                val legacy = if (version == 1) frames.read<Cursor>() else null
                val revision = legacy?.revision ?: input.readLong()
                require(revision in 0..MAX_RECORDS)
                val expected = if (legacy == null) ByteArray(32).also(input::readFully) else null
                val generation = legacy?.generation ?: frames.read<String>()
                require(generation.isNotBlank())
                val starter = when (version) {
                    4, 5 -> frames.read<StarterCatalog>()
                    3 -> StarterCatalog.Everyday
                    else -> StarterCatalog.Original
                }
                val journal = Journal(generation, starter, legacySnapshot = version <= 4)
                repeat(revision.toInt()) {
                    currentCoroutineContext().ensureActive()
                    val record = frames.read<Record>()
                    require(record.committedAt <= exportedAt)
                    require(journal.post(record.command, Instant.ofEpochMilli(record.committedAt)))
                }
                require(input.read() == -1 && inflater.finished() && inflater.bytesRead == compressed.size.toLong())
                if (legacy != null) require(journal.cursor == legacy)
                else require(checksum(journal.cursor).contentEquals(expected))
                if (version <= 4) journal.finishLegacyImport()
                return StagedSnapshot(exportedAt, journal)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: UnknownVersion) {
            throw BackupFileException(BackupFileException.Reason.Incompatible, "This snapshot needs a different version of Gasta.")
        } catch (_: Exception) {
            throw BackupFileException(BackupFileException.Reason.Damaged, "This snapshot is incomplete or its journal does not reconcile. Check the date and file.")
        } finally {
            inflater.end()
        }
    }

    private class UnknownVersion : IOException()

    private class Frames(private val stream: DataInputStream, version: Int) {
        private var remaining = MAX_EXPANDED - if (version == 1) 12 else 52

        inline fun <reified T> read(): T {
            val size = stream.readInt()
            require(size in 1..MAX_RECORD_BYTES && size + 4 <= remaining)
            remaining -= size + 4
            val bytes = ByteArray(size)
            stream.readFully(bytes)
            val source = bytes.decodeToString(throwOnInvalidSequence = true)
            val decoded = codec.decodeFromString<T>(source)
            // Reject duplicate keys and missing IDs. Decoding a default-generated
            // ID must never silently create an identity during recovery.
            require(codec.encodeToString(decoded) == source)
            return decoded
        }
    }
}
