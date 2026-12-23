package com.ggervzsss.gasta.storage.backup

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import com.ggervzsss.gasta.ledger.Cursor
import com.ggervzsss.gasta.ledger.Journal
import com.ggervzsss.gasta.ledger.Position
import com.ggervzsss.gasta.ledger.budgetDay
import com.ggervzsss.gasta.ledger.newId
import com.ggervzsss.gasta.ledger.references
import com.ggervzsss.gasta.storage.ActivityRow
import com.ggervzsss.gasta.storage.AuditRow
import com.ggervzsss.gasta.storage.EdgeRow
import com.ggervzsss.gasta.storage.Head
import com.ggervzsss.gasta.storage.IntentRow
import com.ggervzsss.gasta.storage.MovementRow
import com.ggervzsss.gasta.storage.RoomLedger
import com.ggervzsss.gasta.storage.codec
import com.ggervzsss.gasta.storage.decode
import com.ggervzsss.gasta.storage.record
import com.ggervzsss.gasta.storage.inActivity
import java.security.MessageDigest
import java.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString

class RestorePreview internal constructor(
    val exportedAt: Long,
    val recordCount: Int,
    val entryCount: Int,
    val position: Position,
    val expected: Cursor,
    internal val fileDigest: ByteArray,
)

/** Run only after opening the ledger with RoomLedger.home(). */
class LedgerBackups(private val ledger: RoomLedger, private val clock: Clock) {
    private val db = ledger.db
    private val dao = db.journal()

    suspend fun exportPortable(): ByteArray = withContext(Dispatchers.IO) {
        exportChecked(null, expected = null)
    }

    suspend fun export(passphrase: CharArray): ByteArray = withContext(Dispatchers.IO) {
        exportChecked(passphrase, expected = null)
    }

    suspend fun preview(file: ByteArray, passphrase: CharArray? = null): RestorePreview = withContext(Dispatchers.IO) {
        val expected = ledger.current()
        val input = checkedCopy(file)
        val staged = verify(input, passphrase)
        val cursor = staged.journal.cursor
        RestorePreview(
            staged.exportedAt,
            cursor.revision.toInt(),
            staged.journal.active().size,
            cursor.position.on(budgetDay(clock.instant()).toString()),
            expected,
            digest(input),
        )
    }

    /**
     * After explicit confirmation, [saveRollback] must persist the supplied file
     * in a new durable location, close it and return bytes read back from disk.
     * A failed write or changed ledger leaves the live database untouched.
     */
    suspend fun restore(
        preview: RestorePreview,
        file: ByteArray,
        passphrase: CharArray?,
        rollbackSecret: CharArray = requireNotNull(passphrase),
        saveRollback: suspend (ByteArray) -> ByteArray,
    ): Unit = withContext(Dispatchers.IO) {
        val input = checkedCopy(file)
        require(digest(input).contentEquals(preview.fileDigest)) { "The file changed. Preview it again." }
        checkCurrent(preview.expected)
        val incoming = verify(input, passphrase)
        val rollback = exportChecked(rollbackSecret, preview.expected)
        val rollbackDigest = digest(rollback)
        check(digest(saveRollback(rollback)).contentEquals(rollbackDigest)) {
            "Could not verify the rollback copy. Your ledger is unchanged."
        }
        db.withWriteTransaction {
            checkCurrent(preview.expected)
            install(incoming.journal)
            currentCoroutineContext().ensureActive()
        }
    }

    /** Start a new generation only after an authenticated, durable rollback was read back. */
    suspend fun startFresh(
        expected: Cursor,
        passphrase: CharArray,
        saveRollback: suspend (ByteArray) -> ByteArray,
    ): Unit = withContext(Dispatchers.IO) {
        checkCurrent(expected)
        val original = exportChecked(passphrase, expected)
        val expectedDigest = digest(original)
        check(digest(saveRollback(original)).contentEquals(expectedDigest))
        db.withWriteTransaction {
            checkCurrent(expected)
            install(Journal(newId()))
            currentCoroutineContext().ensureActive()
        }
    }

    private suspend fun exportChecked(passphrase: CharArray?, expected: Cursor?): ByteArray {
        passphrase?.let(PortableBackup::validatePassphrase)
        val snapshot = db.withReadTransaction {
            val cursor = ledger.current()
            if (expected != null) checkCurrent(expected)
            check(dao.head()?.revision == cursor.revision && dao.historyCount() == cursor.revision) {
                "The journal does not match its ledger header."
            }
            val now = clock.instant()
            val compressed = SnapshotCodec.encode(cursor, now.toEpochMilli()) { after ->
                dao.historyAfter(after).map { row ->
                    val record = row.record()
                    check(row.id == record.command.id && row.revision == record.command.revision + 1L)
                    check(row.payload == codec.encodeToString(record))
                    record
                }
            }
            val staged = SnapshotCodec.stage(compressed, now)
            checkActivity(staged.journal)
            compressed
        }
        try {
            val file = if (passphrase == null) PortableBackup.portable(snapshot) else PortableBackup.seal(snapshot, passphrase)
            val decrypted = PortableBackup.open(file, passphrase)
            try {
                check(decrypted.contentEquals(snapshot)) { "The backup did not pass verification." }
            } finally {
                decrypted.fill(0)
            }
            return file
        } finally {
            snapshot.fill(0)
        }
    }

    private suspend fun checkActivity(journal: Journal) {
        val count = dao.activityCount()
        check(count == journal.active().size) { "The activity count does not match the journal." }
        var last = 0L
        var seen = 0
        while (seen < count) {
            val batch = dao.activityAfter(last)
            check(batch.isNotEmpty())
            for (row in batch) {
                val posted = checkNotNull(journal.find(row.id))
                check(posted == row.decode() && posted.sequence == row.seq &&
                    posted.entry.day == row.day && posted.entry.at == row.at && row.visible == posted.inActivity()
                ) { "Activity does not match the journal." }
                last = row.seq
                seen++
            }
        }
    }

    private suspend fun checkCurrent(expected: Cursor) {
        check(expected == ledger.current()) { "The ledger changed. Preview the backup again." }
    }

    private suspend fun verify(input: ByteArray, passphrase: CharArray?): StagedSnapshot {
        val compressed = PortableBackup.open(input, passphrase)
        return try {
            SnapshotCodec.stage(compressed, clock.instant())
        } finally {
            compressed.fill(0)
        }
    }

    private fun checkedCopy(file: ByteArray): ByteArray {
        require(file.size <= PortableBackup.MAX_FILE_BYTES) { "The file is too large." }
        return file.copyOf()
    }

    private fun digest(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

    private suspend fun install(journal: Journal) {
        dao.clearEdges()
        dao.clearMovements()
        dao.clearActivity()
        dao.clearAudit()
        dao.clearIntents()

        // Rebase only the generation token. Revision, operation ID, entry IDs,
        // timestamps, links and the whole correction history remain stable.
        val cursor = journal.cursor.copy(generation = newId())
        for (batch in journal.history().chunked(128)) {
            currentCoroutineContext().ensureActive()
            dao.insertHistory(batch.map { record ->
                val command = record.command.copy(generation = cursor.generation)
                IntentRow(command.id, command.revision + 1, codec.encodeToString(record.copy(command = command)))
            })
            dao.index(batch.flatMap { record ->
                val command = record.command
                val affected = (command.add + command.replace).map { it.id } + command.remove
                affected.map { AuditRow(command.id, it) }
            })
        }
        for (batch in journal.active().chunked(128)) {
            currentCoroutineContext().ensureActive()
            dao.insertActivity(batch.map { posted ->
                val entry = posted.entry
                ActivityRow(entry.id, entry.day, entry.at, posted.sequence, codec.encodeToString(posted), posted.inActivity())
            })
            dao.move(batch.flatMap { posted ->
                posted.effect.changes.map { MovementRow(posted.entry.id, it.key, it.value) }
            })
            dao.link(batch.flatMap { posted ->
                posted.entry.action.references().distinct().map { EdgeRow(posted.entry.id, it) }
            })
        }
        dao.advance(Head(revision = cursor.revision, cursor = codec.encodeToString(cursor)))
        checkCurrent(cursor)
        check(dao.historyCount() == cursor.revision)
        checkActivity(journal)
    }
}
