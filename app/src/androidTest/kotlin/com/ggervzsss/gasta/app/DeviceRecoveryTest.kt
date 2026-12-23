package com.ggervzsss.gasta.app

import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.RoomLedger
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** No production names, existing files, backup providers or changes to the system clock. */
@RunWith(AndroidJUnit4::class)
class DeviceRecoveryTest {
    @Test fun encryptedRolloverAndRollback() {
        requireFixtureDevice()
        // Keep the isolated process in the foreground during the legacy import checks.
        ActivityScenario.launch(ComponentActivity::class.java).use {
            runBlocking { checkRecovery() }
        }
    }

    private suspend fun checkRecovery() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(expectedTestTarget(), context.packageName)
        val source = "source-${newId()}.db"
        val clean = "clean-${newId()}.db"
        val file = File.createTempFile("rollback", ".gasta", context.cacheDir)
        val key = newId().toCharArray()
        val zone = ZoneId.of("Asia/Manila")
        val first = Instant.parse("2026-12-31T20:05:00Z")
        val second = Instant.parse("2027-01-01T20:00:00Z")
        val day = Clock.fixed(second, zone)
        val wallet = Entry(OpenAccount("Wallet", 100000), first.toEpochMilli(), zone.id)
        val hold = Entry(Hold("Lunch", 10000), first.toEpochMilli(), zone.id)
        val receipt = Entry(Purchase(calculate("50+35").cents), first.toEpochMilli(), zone.id)
        try {
            val cmd = RoomLedger.open(context, Clock.fixed(first,zone), source).use { store ->
                store.save(store.home().command(add = listOf(wallet)))
                store.save(store.home().setup(first, zone, 0, mapOf(wallet.id to 50000)))
                store.save(store.home().command(add = listOf(hold)))
                val cmd = store.home().command(add = listOf(receipt))
                store.save(cmd)
                cmd
            }
            RoomLedger.open(context, Clock.fixed(first,zone), source).use { store ->
                store.save(cmd)
                assertEquals(31500, store.home().position.available)
                store.save(store.home().command(replace = listOf(receipt.copy(action = Purchase(8000))), reason = "Correct fare"))
                store.save(store.home().command(add = listOf(Entry(Release(hold.id), first.toEpochMilli(),zone.id))))
            }
            val export = RoomLedger.open(context, day, source).use { store ->
                val h = store.home()
                assertEquals(42000, h.position.pending.values.total())
                val carry = h.setup(second, zone, 0)
                store.save(carry)
                store.save(carry)
                LedgerBackups(store, day).export(key)
            }
            RoomLedger.open(context, day, clean).use { store ->
                val empty = store.home()
                assertEquals(0, empty.cursor.revision)
                val backups = LedgerBackups(store,day)
                val preview = backups.preview(export,key)
                val damaged = export.clone()
                damaged[damaged.lastIndex] = (damaged.last().toInt() xor 1).toByte()
                assertTrue(runCatching { backups.preview(damaged,key) }.exceptionOrNull() is IOException)
                assertTrue(runCatching { backups.restore(preview,export,key) { throw IOException() } }.isFailure)
                assertEquals(empty,store.home())
                backups.restore(preview,export,key) {
                    file.outputStream().use { out -> out.write(it); out.fd.sync() }
                    file.readBytes()
                }
                assertEquals(0, backups.preview(file.readBytes(),key).recordCount)
                assertTrue(runCatching { store.save(cmd) }.isFailure)
            }
            RoomLedger.open(context,day,clean).use { store ->
                val h = store.home()
                val period = Period("2027-01-01","2027-12-31")
                assertEquals(42000, h.position.available)
                assertEquals(50000, h.position.balance(wallet.id))
                assertEquals(92000,h.position.holdings)
                assertEquals(8000, store.report(period).spending)
                assertEquals(0,store.report(Period("2026-12-01","2026-12-31")).spending)
                assertEquals(1,store.read(period,30).count { it.entry.action is Purchase })
                assertEquals(1,store.read(period,30).count { it.entry.action is Claim })
                assertEquals(2,store.changes(receipt.id).size)
                val backups = LedgerBackups(store,day)
                assertTrue(runCatching {
                    backups.startFresh(h.cursor,key) { it.copyOf(it.size-1) }
                }.isFailure)
                assertEquals(h,store.home())
                backups.startFresh(h.cursor,key) {
                    file.outputStream().use { out -> out.write(it); out.fd.sync() }
                    file.readBytes()
                }
                assertEquals(0,store.home().position.holdings)
                assertNotEquals(h.cursor.generation,store.home().cursor.generation)
                assertEquals(h.position,backups.preview(file.readBytes(),key).position)
                assertTrue(runCatching { store.save(h.command(add = listOf(receipt))) }.isFailure)
            }
        } finally {
            key.fill(0.toChar())
            file.delete()
            context.deleteDatabase(source)
            context.deleteDatabase(clean)
        }
    }
}
