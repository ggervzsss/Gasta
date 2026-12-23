package com.ggervzsss.gasta.storage.backup

import android.content.Context
import androidx.room3.Room
import androidx.room3.executeSQL
import androidx.room3.withWriteTransaction
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ggervzsss.gasta.ledger.CASH
import com.ggervzsss.gasta.ledger.Entry
import com.ggervzsss.gasta.ledger.Hold
import com.ggervzsss.gasta.ledger.OpenAccount
import com.ggervzsss.gasta.ledger.OpenSheet
import com.ggervzsss.gasta.ledger.Period
import com.ggervzsss.gasta.ledger.PersonAmount
import com.ggervzsss.gasta.ledger.Purchase
import com.ggervzsss.gasta.ledger.Start
import com.ggervzsss.gasta.ledger.newId
import com.ggervzsss.gasta.storage.GastaDatabase
import com.ggervzsss.gasta.storage.RoomLedger
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LedgerBackupsTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val now = Instant.parse("2026-12-31T22:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val at = now.toEpochMilli()
    private val zone = "Asia/Manila"
    private val phrase = newId().toCharArray()

    private fun open(name: String): RoomLedger {
        val db = Room.databaseBuilder<GastaDatabase>(context, name)
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
        return RoomLedger(db, clock)
    }

    private suspend fun isolated(test: suspend (name: String, file: File) -> Unit) {
        val name = "test-backup-${newId()}.db"
        val file = File.createTempFile("test-rollback-", ".gasta", context.cacheDir)
        try {
            test(name, file)
        } finally {
            context.deleteDatabase(name)
            file.delete()
        }
    }

    private fun File.saveAndRead(bytes: ByteArray): ByteArray {
        outputStream().use { out ->
            out.write(bytes)
            out.fd.sync()
        }
        return inputStream().use(PortableBackup::read)
    }

    @Test fun largeNotesRoundTripThroughRoomAndRollback() = runBlocking {
        isolated { name, file ->
            val note = OpenSheet("Sample", amount = 100, description = "ñ".repeat(512))
            open(name).use { ledger ->
                val backup = LedgerBackups(ledger, clock)
                val entries = List(1000) { Entry(note, at, zone) }
                ledger.save(ledger.home().command(add = entries))
                val expected = ledger.home().position
                val bytes = backup.exportPortable()
                val preview = backup.preview(bytes)
                assertEquals(1000, preview.entryCount)
                assertTrue(ledger.activityDays(now.atZone(clock.zone).toLocalDate(),
                    now.atZone(clock.zone).toLocalDate().plusDays(1)).isEmpty())
                backup.restore(preview, bytes, null, phrase) { file.saveAndRead(it) }
                assertEquals(expected, ledger.home().position)
                assertEquals(expected, backup.preview(file.readBytes(), phrase).position)
            }
        }
    }

    @Test fun androidReadsIndependentUnicodeFixture() {
        val file = Base64.getDecoder().decode(
            "R0FTVEFCSwEAAAAUAAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGyAbwC9IT+VpSpUxP8BvOA0Wy+JBauCVbmNcsSB5nMTjtP2KoA=="
        )
        val input = "abc₱ñ e\u0301🪙\u0000 xyz".toCharArray()
        assertArrayEquals("Gasta 测试 ₱0.01".toByteArray(), PortableBackup.open(file, input))
    }

    @Test fun v40CleanRecoveryRebuildsBalancesDebtsAndHistoryAndInvalidatesOldCommands() = runBlocking {
        val wallet = Entry(OpenAccount("Wallet", 50_000), at, zone)
        val lender = PersonAmount("Sam", 5_000)
        val borrower = PersonAmount("Jo", 6_000)
        val receipt = Entry(
            Purchase(
                20_000, mapOf(CASH to 6_000L, wallet.id to 9_000L),
                borrowed = listOf(lender), advanced = listOf(borrower),
            ),
            at, zone,
        )
        lateinit var export: ByteArray
        isolated { name, _ ->
            open(name).use { ledger ->
                ledger.save(ledger.home().command(add = listOf(
                    wallet, Entry(Start(50_000), at, zone), Entry(Hold("Lunch", 10_000), at, zone),
                )))
                val save = ledger.home().command(add = listOf(receipt))
                ledger.save(save)
                ledger.save(save)
                export = LedgerBackups(ledger, clock).export(phrase)
            }
        }
        isolated { name, rollback ->
            open(name).use { ledger ->
                val before = ledger.home()
                val backups = LedgerBackups(ledger, clock)
                val preview = backups.preview(export, phrase)
                assertEquals(before, ledger.home())
                assertEquals(4, preview.entryCount)
                assertEquals(2, preview.recordCount)
                backups.restore(preview, export, phrase) { rollback.saveAndRead(it) }
                assertNotEquals(before.cursor.generation, ledger.home().cursor.generation)
                val stale = before.command(add = listOf(wallet))
                assertTrue(runCatching { ledger.save(stale) }.exceptionOrNull() is IllegalArgumentException)
                assertEquals(0, backups.preview(rollback.readBytes(), phrase).entryCount)
            }
            open(name).use { ledger ->
                val after = ledger.home()
                assertEquals(34_000L, after.position.available)
                assertEquals(41_000L, after.position.accounts.getValue(wallet.id).balance)
                assertEquals(5_000L, after.position.debts.getValue(lender.id).due)
                assertEquals(6_000L, after.position.debts.getValue(borrower.id).due)
                assertEquals(receipt, ledger.detail(receipt.id)?.entry)
                assertEquals(receipt, ledger.changes(receipt.id).single().command.add.single())
                val period = Period("2027-01-01", "2027-12-31")
                val report = ledger.report(period)
                assertEquals(14_000L, report.spending)
                assertEquals(15_000L, report.outflow)
                assertEquals(2, ledger.read(period.copy(account = wallet.id), 50).size)
                val backups = LedgerBackups(ledger, clock)
                val repeated = backups.preview(backups.export(phrase), phrase)
                assertEquals(after.position, repeated.position)
            }
        }
    }

    @Test fun v13RollbackAndStalePreviewFailuresLeaveLiveHistoryIntact() = runBlocking {
        isolated { name, rollback ->
            open(name).use { ledger ->
                val backups = LedgerBackups(ledger, clock)
                ledger.save(ledger.home().command(add = listOf(Entry(Start(50_000), at, zone))))
                val file = backups.export(phrase)
                val expense = Entry(Purchase(8_500), at, zone)
                ledger.save(ledger.home().command(add = listOf(expense)))
                val live = ledger.home()
                val preview = backups.preview(file, phrase)
                val damaged = file.copyOf().apply { this[lastIndex] = (last().toInt() xor 1).toByte() }
                assertTrue(runCatching { backups.preview(damaged, phrase) }.exceptionOrNull() is IOException)
                assertTrue(runCatching {
                    backups.restore(preview, file, phrase) { it.copyOf(it.size - 1) }
                }.exceptionOrNull() is IllegalStateException)
                assertEquals(live, ledger.home())

                // Fail after deletes and history inserts, while rebuilding activity.
                ledger.db.withWriteTransaction {
                    executeSQL(
                        "CREATE TRIGGER failRestore BEFORE INSERT ON ActivityRow " +
                            "BEGIN SELECT RAISE(ABORT, 'test interruption'); END"
                    )
                }
                val failed = runCatching {
                    backups.restore(preview, file, phrase) { rollback.saveAndRead(it) }
                }
                assertTrue(failed.isFailure)
                assertEquals(live, ledger.home())
                assertEquals(expense, ledger.changes(expense.id).single().command.add.single())
                assertEquals(live.position, backups.preview(rollback.readBytes(), phrase).position)
                ledger.db.withWriteTransaction { executeSQL("DROP TRIGGER failRestore") }

                val race = runCatching {
                    backups.restore(preview, file, phrase) {
                        ledger.save(live.command(add = listOf(Entry(Purchase(500), at, zone))))
                        rollback.saveAndRead(it)
                    }
                }
                assertTrue(race.exceptionOrNull() is IllegalStateException)
                assertEquals(41_000L, ledger.home().position.available)
            }
            open(name).use { ledger -> assertEquals(41_000L, ledger.home().position.available) }
        }
    }
}
