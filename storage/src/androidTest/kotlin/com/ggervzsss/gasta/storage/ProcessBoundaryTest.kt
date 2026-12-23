package com.ggervzsss.gasta.storage

import android.os.Build
import android.os.Process
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.ledger.*
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Invoke in three different processes with the same fresh fixture UUID in the isolated storage test app.
 * The first two invocations must terminate during the indicated phase. Only the third returns.
 */
@RunWith(AndroidJUnit4::class)
class ProcessBoundaryTest {
    @Test fun v15v18v40RetryAcrossActualProcessDeath() {
        val args = InstrumentationRegistry.getArguments()
        val mode = args.getString("disposable")
        assumeTrue(mode in listOf("Gasta", "GastaVerification") && args.containsKey("phase"))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName == "com.ggervzsss.gasta.storage.test")
        // Only terminate the storage instrument's own process, never an app under test.
        check(context.applicationInfo.uid == Process.myUid())
        if (mode == "Gasta") check(Build.HARDWARE in listOf("ranchu","goldfish"))
        else check(Build.MODEL == "Infinix X670")
        val fixture = java.util.UUID.fromString(requireNotNull(args.getString("fixture"))).toString()
        val name = "boundary-$fixture.db"
        val request = File(context.filesDir, "request-$fixture")
        val marker = File(context.filesDir, "phase-$fixture")
        val zone = ZoneId.of("Asia/Manila")
        val clock = Clock.fixed(Instant.parse("2027-01-01T12:00:00Z"),zone)
        fun entry(a: Action) = Entry(a,clock.millis(),zone.id)
        fun open(stop: () -> Unit = {}) = RoomLedger(
            Room.databaseBuilder<GastaDatabase>(context,name)
                .setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build(),
            clock,stop,
        )
        fun interrupt(phase: String): Nothing {
            marker.writeText(phase)
            Process.killProcess(Process.myPid())
            error("Expected process to stop")
        }

        runBlocking {
            when (args.getString("phase")) {
                "before" -> {
                    check(!context.getDatabasePath(name).exists() && !request.exists() && !marker.exists())
                    val wallet = entry(OpenAccount("Wallet",50000))
                    val purchase = entry(Purchase(20000,mapOf(CASH to 6000L,wallet.id to 9000L),
                        borrowed = listOf(PersonAmount("Sam",5000)),advanced = listOf(PersonAmount("Jo",6000))))
                    val cmd = open().use { ledger ->
                        ledger.save(ledger.home().command(add = listOf(wallet,entry(Start(50000)),entry(Hold("Lunch",10000)))))
                        ledger.home().command(add = listOf(purchase))
                    }
                    request.writeText(codec.encodeToString(cmd))
                    open { interrupt("before") }.use { it.save(cmd) }
                    fail("Commit passed the interruption point")
                }
                "after" -> {
                    assertEquals("before",marker.readText())
                    val cmd = codec.decodeFromString<Command>(request.readText())
                    open().use { ledger ->
                        assertFalse(ledger.committed(cmd.id))
                        assertNull(ledger.detail(cmd.add.single().id))
                        val p = ledger.home().position
                        assertEquals(40000L,p.available)
                        assertEquals(50000L,p.accounts.values.single().balance)
                        assertTrue(p.debts.isEmpty())
                        ledger.save(cmd)
                        interrupt("after")
                    }
                }
                "verify" -> {
                    assertEquals("after",marker.readText())
                    val cmd = codec.decodeFromString<Command>(request.readText())
                    open().use { ledger ->
                        assertTrue(ledger.committed(cmd.id))
                        assertEquals(cmd.add.single(),ledger.detail(cmd.add.single().id)?.entry)
                        val before = ledger.home()
                        ledger.save(cmd)
                        assertEquals(before,ledger.home())
                        val p = before.position
                        assertEquals(34000L,p.available)
                        assertEquals(41000L,p.accounts.values.single().balance)
                        assertEquals(mapOf("Sam" to 5000L, "Jo" to 6000L),p.debts.values.associate { it.person to it.due })
                        val period = Period("2027-01-01","2027-01-01")
                        assertEquals(1,ledger.read(period,100).count { it.entry.action is Purchase })
                        assertEquals(14000L,ledger.report(period).spending)
                    }
                    check(context.deleteDatabase(name) && marker.delete() && request.delete())
                }
                else -> error("Unknown test phase")
            }
        }
    }
}
