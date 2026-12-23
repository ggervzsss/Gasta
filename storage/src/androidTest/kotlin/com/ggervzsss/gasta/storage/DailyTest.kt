package com.ggervzsss.gasta.storage

import android.content.Context
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.io.File
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DailyTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val zone = ZoneId.of("Asia/Manila")
    private var now = Instant.parse("2026-12-31T20:05:00Z")
    private fun entry(a: Action) = Entry(a, now.toEpochMilli(), zone.id)
    private fun open(name: String, fail: () -> Unit = {}) = RoomLedger(
        Room.databaseBuilder<GastaDatabase>(context, name)
            .setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build(),
        Clock.fixed(now, zone), fail,
    )

    @Test fun firstWorkflowSurvivesReopenConcurrentCarryAndFreshRestore() = runBlocking {
        val db = "first-${newId()}.db"
        val other = "restore-${newId()}.db"
        val file = File.createTempFile("ledger", ".gasta", context.cacheDir)
        val secret = newId().toCharArray()
        try {
            val wallet = entry(OpenAccount("Wallet", 100000))
            val hold = entry(Hold("Lunch", 10000))
            val fare = entry(Purchase(calculate("50+35").cents))
            val save = open(db).use { ledger ->
                ledger.save(ledger.home().command(add = listOf(wallet)))
                ledger.save(ledger.home().setup(now, zone, 0, mapOf(wallet.id to 50000)))
                ledger.save(ledger.home().command(add = listOf(hold)))
                val h = ledger.home()
                assertEquals(40000, h.position.available)
                val cmd = h.command(add = listOf(fare))
                assertEquals(31500, ledger.preview(cmd).cursor.position.available)
                assertEquals(40000, ledger.home().position.available)
                cmd
            }
            open(db) { error("Simulated interruption before commit") }.use { ledger ->
                assertTrue(runCatching { ledger.save(save) }.isFailure)
            }
            open(db).use { ledger ->
                assertFalse(ledger.committed(save.id))
                assertEquals(40000, ledger.home().position.available)
                ledger.save(save)
            }
            open(db).use { ledger ->
                ledger.save(save)
                assertEquals(31500, ledger.home().position.available)
                val edit = ledger.home().command(replace = listOf(fare.copy(action = Purchase(8000))), reason = "Correct fare")
                ledger.save(edit)
                ledger.save(edit)
                assertEquals(32000, ledger.home().position.available)
                ledger.save(ledger.home().command(add = listOf(entry(Release(hold.id)))))
                assertEquals(42000, ledger.home().position.available)
            }
            now = Instant.parse("2027-01-01T20:00:00Z")
            val clock = Clock.fixed(now, zone)
            open(db).use { ledger ->
                val h = ledger.home()
                assertEquals(42000, h.position.pending.values.total())
                val attempts = List(2) {
                    val cmd = h.setup(now, zone, 0)
                    async(Dispatchers.IO) { runCatching { ledger.save(cmd) } }
                }.awaitAll()
                assertEquals(1, attempts.count { it.isSuccess })
                assertEquals(1, attempts.count { it.exceptionOrNull() is IllegalArgumentException })
                assertEquals(42000, ledger.home().position.available)
                val from = budgetDay(now).minusDays(1)
                val through = budgetDay(now)
                val days = ledger.activityDays(from, through)
                assertEquals(setOf(from, through), days)
                assertEquals(ledger.report(Period(from.toString(), through.toString())).daily.keys, days)
                assertTrue(ledger.activityDays(through.plusDays(1), through.plusDays(2)).isEmpty())
                val bytes = LedgerBackups(ledger, clock).export(secret)
                file.writeBytes(bytes)
                assertArrayEquals(bytes, file.readBytes())
            }
            open(other).use { ledger ->
                assertEquals(0, ledger.home().position.holdings)
                val backup = LedgerBackups(ledger, clock)
                val bytes = file.readBytes()
                val preview = backup.preview(bytes, secret)
                val rollback = File.createTempFile("previous", ".gasta", context.cacheDir)
                try {
                    backup.restore(preview, bytes, secret) { rollback.writeBytes(it); rollback.readBytes() }
                } finally { rollback.delete() }
            }
            open(other).use { ledger ->
                val h = ledger.home()
                assertEquals(92000, h.position.holdings)
                assertEquals(42000, h.position.available)
                assertEquals(50000, h.position.balance(wallet.id))
                val period = Period("2027-01-01", "2027-12-31")
                assertEquals(8000, ledger.report(period).spending)
                assertEquals(0, ledger.report(Period("2026-12-01", "2026-12-31")).spending)
                val rows = ledger.read(period, 20)
                assertEquals(1, rows.count { it.entry.action is Claim })
                assertEquals(1, rows.count { it.entry.action is Purchase })
                assertEquals(2, ledger.changes(fare.id).size)
                assertTrue(runCatching { ledger.save(save) }.isFailure)
            }
        } finally {
            secret.fill(0.toChar())
            context.deleteDatabase(db)
            context.deleteDatabase(other)
            file.delete()
        }
        Unit
    }
}
