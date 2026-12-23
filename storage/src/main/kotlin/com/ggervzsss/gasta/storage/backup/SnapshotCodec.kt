package com.ggervzsss.gasta.storage.backup

import com.ggervzsss.gasta.ledger.Cursor
import com.ggervzsss.gasta.ledger.Journal
import com.ggervzsss.gasta.ledger.Record
import com.ggervzsss.gasta.storage.codec
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.time.Instant
import java.util.zip.DeflaterOutputStream
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.encodeToString

internal class StagedSnapshot(val exportedAt: Long, val journal: Journal)

/**
 * V1 is a zlib stream containing a version, a timestamp, the expected cursor,
 * then one framed UTF-8 record per revision. Balances and indexes are rebuilt
 * from the journal. Never copy a database or its WAL while it is in use.
 */
internal object SnapshotCodec {
    private const val VERSION = 1
    private const val MAX_RECORDS = 60_000L
    private const val MAX_FRAME = 1024 * 1024
    private const val MAX_EXPANDED = 32 * 1024 * 1024

    // Read batches inside one database read transaction. The payload is opaque
    // until the later independent decode and replay check.
    suspend fun encode(
        expected: Cursor,
        exportedAt: Long,
        batchAfter: suspend (Long) -> List<Record>,
    ): ByteArray {
        require(expected.revision in 0..MAX_RECORDS) { "This ledger exceeds the backup record limit." }
        val bytes = ByteArrayOutputStream()
        DataOutputStream(DeflaterOutputStream(bytes)).use { out ->
            out.writeInt(VERSION)
            out.writeLong(exportedAt)
            fun writeFrame(json: String) {
                val data = json.encodeToByteArray(throwOnInvalidSequence = true)
                require(data.size in 1..MAX_FRAME && out.size() + 4 + data.size <= MAX_EXPANDED) {
                    "The ledger exceeds the backup size limit."
                }
                out.writeInt(data.size)
                out.write(data)
                require(bytes.size() <= PortableBackup.MAX_SNAPSHOT_BYTES) { "The backup exceeds 16 MiB." }
            }
            writeFrame(codec.encodeToString(expected))
            var revision = 0L
            while (revision < expected.revision) {
                currentCoroutineContext().ensureActive()
                val batch = batchAfter(revision)
                check(batch.isNotEmpty()) { "Part of the journal is missing." }
                for (record in batch) {
                    check(record.command.revision == revision && revision < expected.revision) {
                        "The journal revisions do not match."
                    }
                    writeFrame(codec.encodeToString(record))
                    revision++
                }
            }
        }
        require(bytes.size() <= PortableBackup.MAX_SNAPSHOT_BYTES) { "The backup exceeds 16 MiB." }
        return bytes.toByteArray()
    }

    /** A rejected import cannot surface parser exceptions containing ledger data. */
    suspend fun stage(compressed: ByteArray, now: Instant): StagedSnapshot {
        val inflater = Inflater()
        try {
            require(compressed.size in 1..PortableBackup.MAX_SNAPSHOT_BYTES)
            val source = InflaterInputStream(compressed.inputStream(), inflater)
            DataInputStream(source).use { input ->
                if (input.readInt() != VERSION) throw UnknownVersion()
                val exportedAt = input.readLong()
                require(exportedAt <= now.toEpochMilli())
                val frames = Frames(input)
                val expected = frames.read<Cursor>()
                require(expected.revision in 0..MAX_RECORDS && expected.generation.isNotBlank())
                val journal = Journal(expected.generation)
                repeat(expected.revision.toInt()) {
                    currentCoroutineContext().ensureActive()
                    val record = frames.read<Record>()
                    require(record.committedAt <= exportedAt)
                    require(journal.post(record.command, Instant.ofEpochMilli(record.committedAt)))
                }
                require(input.read() == -1 && inflater.finished() && inflater.bytesRead == compressed.size.toLong())
                require(journal.cursor == expected)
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

    private class Frames(private val stream: DataInputStream) {
        private var remaining = MAX_EXPANDED - 12

        inline fun <reified T> read(): T {
            val size = stream.readInt()
            require(size in 1..MAX_FRAME && size + 4 <= remaining)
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
