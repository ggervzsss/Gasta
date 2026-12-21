package com.ggervzsss.gasta.app

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.RoomLedger
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Fresh private databases only. Includes close and reopen between every recovery phase. */
@RunWith(AndroidJUnit4::class)
class FinancialRecoveryTest {
    private val zone = ZoneId.of("Asia/Manila")
    private val instant = Instant.parse("2027-01-01T00:00:00Z")
    private val clock = Clock.fixed(instant,zone)
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun entry(a: Action) = Entry(a,instant.toEpochMilli(),zone.id)
    private fun open(name: String) = RoomLedger.open(context,clock,name)
    private val period = Period("2027-01-01","2027-12-31")

    @Test fun v24v40MixedReceiptSurvivesRetryRecoveryRepaymentsAndReversal() = runBlocking {
        assertEquals("com.ggervzsss.gasta.app.debug",context.packageName)
        val key = newId().toCharArray()
        val source = "original-${newId()}.db"
        val target = "recovered-${newId()}.db"
        val rollback = File.createTempFile("rollback",".gasta",context.cacheDir)
        val wallet = entry(OpenAccount("Wallet",50000))
        val lender = PersonAmount("Sam",5000)
        val borrower = PersonAmount("Jo",6000)
        val item = entry(Purchase(20000,mapOf(CASH to 6000L,wallet.id to 9000L),
            borrowed = listOf(lender),advanced = listOf(borrower)))
        val pay = entry(Repay(lender.id,1000,account = wallet.id))
        val collect = entry(Repay(borrower.id,2000,account = wallet.id))
        suspend fun checkPurchase(ledger: RoomLedger) {
            val h = ledger.home()
            val p = h.position
            assertEquals(34000,p.available)
            assertEquals(41000,p.balance(wallet.id))
            assertEquals(5000,p.debts.getValue(lender.id).due)
            assertEquals(6000,p.debts.getValue(borrower.id).due)
            assertEquals(1,h.recent.count { it.entry.action is Purchase })
            assertEquals(14000,ledger.report(period).spending)
            assertEquals(15000,ledger.report(period).outflow)
            assertEquals(item,ledger.detail(item.id)?.entry)
        }
        try {
            val saved = open(source).use { ledger ->
                ledger.save(ledger.home().command(add = listOf(wallet,entry(Start(50000)),entry(Hold("Lunch",10000)))))
                val command = ledger.home().command(add = listOf(item))
                ledger.save(command)
                command
            }
            val bytes = open(source).use { ledger ->
                ledger.save(saved)
                val replaced = saved.copy(add = listOf(item.copy(note = "different intent")))
                assertTrue(runCatching { ledger.save(replaced) }.exceptionOrNull() is IllegalArgumentException)
                checkPurchase(ledger)
                LedgerBackups(ledger,clock).export(key)
            }
            open(target).use { ledger ->
                val old = ledger.home()
                val backups = LedgerBackups(ledger,clock)
                val preview = backups.preview(bytes,key)
                assertEquals(old,ledger.home())
                backups.restore(preview,bytes,key) {
                    rollback.outputStream().use { stream -> stream.write(it); stream.fd.sync() }
                    rollback.readBytes()
                }
                assertTrue(runCatching { ledger.save(saved) }.isFailure)
                assertTrue(runCatching { ledger.save(old.command(add = listOf(wallet))) }.isFailure)
            }
            open(target).use { ledger ->
                checkPurchase(ledger)
                ledger.save(ledger.home().command(add = listOf(collect)))
                ledger.save(ledger.home().command(add = listOf(pay)))
                val current = ledger.home()
                assertEquals(4000,current.position.debts.getValue(lender.id).due)
                assertEquals(4000,current.position.debts.getValue(borrower.id).due)
                assertEquals(42000,current.position.balance(wallet.id))
                val blocked = current.command(remove = listOf(item.id),reason = "Reverse")
                assertTrue(runCatching { ledger.save(blocked) }.isFailure)
                assertEquals(current,ledger.home())
                for (id in listOf(pay.id,collect.id)) {
                    val undo = ledger.home().command(remove = listOf(id),reason = "Undo payment")
                    ledger.save(undo)
                    ledger.save(undo)
                }
                checkPurchase(ledger)
                ledger.save(ledger.home().command(remove = listOf(item.id),reason = "Reverse purchase"))
            }
            open(target).use { ledger ->
                val p = ledger.home().position
                assertEquals(40000,p.available)
                assertEquals(50000,p.balance(wallet.id))
                assertTrue(p.debts.isEmpty())
                assertEquals(0,ledger.report(period).spending)
                assertEquals(0,ledger.report(period).outflow)
                assertEquals(3,ledger.corrections().size)
                assertEquals(2,ledger.changes(item.id).size)
                assertNull(ledger.detail(item.id))
            }
        } finally {
            context.deleteDatabase(source)
            context.deleteDatabase(target)
            rollback.delete()
            key.fill(0.toChar())
        }
        Unit
    }
}
