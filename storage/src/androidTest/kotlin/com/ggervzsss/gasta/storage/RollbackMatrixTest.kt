package com.ggervzsss.gasta.storage

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real file-backed interruption and replay tests. Never open the application's ledger. */
@RunWith(AndroidJUnit4::class)
class RollbackMatrixTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val zone = ZoneId.of("Asia/Manila")
    private val noon = Instant.parse("2027-01-01T04:00:00Z")
    private val tomorrow = noon.plusSeconds(86400)
    private fun event(action: Action, instant: Instant = noon) = Entry(action,instant.toEpochMilli(),zone.id)
    private class Interrupted : RuntimeException()

    private fun isolated(at: Instant = noon, block: suspend RoomLedger.() -> Unit) = runBlocking {
        val name = "atomic-${newId()}.db"
        try {
            RoomLedger.open(context,Clock.fixed(at,zone),name).use { it.block() }
        } finally {
            context.deleteDatabase(name)
        }
        Unit
    }

    // Throw after *all* indices and the new header have been written, before SQLite can commit.
    private suspend fun RoomLedger.interruptThenRetry(command: Command, at: Instant = noon) {
        val prior = home()
        val expected = preview(command)
        val shadow = RoomLedger(db,Clock.fixed(at,zone)) { throw Interrupted() }
        assertTrue(runCatching { shadow.save(command) }.exceptionOrNull() is Interrupted)
        assertEquals(prior,home())
        assertFalse(committed(command.id))
        for (entry in command.add) {
            assertNull(detail(entry.id))
            assertTrue(changes(entry.id).isEmpty())
        }
        for (entry in command.replace.map { it.id } + command.remove) {
            assertNotNull(detail(entry))
            assertTrue(changes(entry).none { it.command.id == command.id })
        }
        save(command)
        save(command)
        assertEquals(expected.cursor,home().cursor)
    }

    @Test fun v06v40TransferAndMixedPurchaseRollBackThenPostOnce() = isolated {
        val wallet = event(OpenAccount("Wallet",55000))
        val bank = event(OpenAccount("Bank",5000))
        save(home().command(add = listOf(wallet,bank,event(Start(40000)),event(Hold("Fare",10000)))))
        val transfer = event(Move(mapOf(wallet.id to 5000L,bank.id to 5000L),CASH))
        interruptThenRetry(home().command(add = listOf(transfer)))
        assertEquals(40000,home().position.available)
        assertEquals(50000,home().position.balance(wallet.id))
        assertEquals(0,home().position.balance(bank.id))
        val sam = PersonAmount("Sam",5000)
        val jo = PersonAmount("Jo",6000)
        val receipt = event(Purchase(20000,mapOf(CASH to 6000L,wallet.id to 9000L),
            borrowed = listOf(sam),advanced = listOf(jo)))
        interruptThenRetry(home().command(add = listOf(receipt)))
        val position = home().position
        assertEquals(34000,position.available)
        assertEquals(41000,position.balance(wallet.id))
        assertEquals(5000,position.debts.getValue(sam.id).due)
        assertEquals(6000,position.debts.getValue(jo.id).due)
        assertEquals(1,changes(receipt.id).size)
        val totals = report(Period(receipt.day,receipt.day))
        assertEquals(14000,totals.spending)
        assertEquals(15000,totals.outflow)
    }

    @Test fun v03v25JointHistoricalChangesAndAllocationFailures() {
        for (saving in listOf(0L,500L,2000L)) isolated(tomorrow) {
            val bank = event(OpenAccount("Bank",10000))
            val buy = event(Purchase(10000))
            val saved = event(Claim(buy.day,bank.id,10000),tomorrow)
            save(home().command(add = listOf(bank,event(Start(20000)),buy,saved,event(Start(),tomorrow))))
            val before = home()
            val edit = before.command(replace = listOf(buy.copy(action = Purchase(8000))),reason = "Correct amount")
            val change = checkNotNull(before.closedChange(edit,buy))
            assertTrue(runCatching {
                change.distribute(mapOf(CASH to 1999L),tomorrow,zone)
            }.exceptionOrNull() is IllegalArgumentException)
            val split = mapOf(bank.id to saving,CASH to 2000L-saving).filterValues { it > 0 }
            val joint = change.distribute(split,tomorrow,zone)
            preview(joint)
            assertEquals(before,home())
            interruptThenRetry(joint,tomorrow)
            assertEquals(saved,detail(saved.id)?.entry)
            assertEquals(20000 + saving,home().position.balance(bank.id))
            assertEquals(2000 - saving,home().position.available)
            assertEquals(8000,report(Period(buy.day,saved.day)).spending)
            assertEquals(2,changes(buy.id).size)
            val late = event(Purchase(4000))
            val correction = checkNotNull(home().closedChange(home().command(add = listOf(late)),null))
            val adjust = correction.reviseClaims(listOf(saved),mapOf(saved.id to 4000L))
            interruptThenRetry(adjust,tomorrow)
            assertEquals(6000,(detail(saved.id)!!.entry.action as Claim).cents)
            assertEquals(16000 + saving,home().position.balance(bank.id))
            assertEquals(12000,report(Period(buy.day,saved.day)).spending)
        }
    }

    @Test fun v26CancelFailurePreservesAccountOnlyExpenseAndBothLedgerSides() = isolated {
        val wallet = event(OpenAccount("GCash",100000))
        val independent = event(Purchase(4000,mapOf(wallet.id to 4000L)))
        save(home().command(add = listOf(wallet,event(Start(0,mapOf(wallet.id to 50000L))),
            event(Move(mapOf(CASH to 10000L),wallet.id)),
            event(Purchase(8000,mapOf(wallet.id to 3000L,CASH to 5000L))),independent)))
        val h = home()
        assertEquals(35000,h.position.cash)
        assertEquals(53000,h.position.balance(wallet.id))
        assertEquals(12000,report(Period(h.today,h.today)).spending)
        interruptThenRetry(h.command(remove = budgetEntries(h.recent,h.today).map { it.entry.id },reason = "Cancel day"))
        assertFalse(home().active)
        assertEquals(96000,home().position.balance(wallet.id))
        assertEquals(4000,report(Period(h.today,h.today)).spending)
        assertEquals(independent,detail(independent.id)!!.entry)
    }

    @Test fun v01v02v08v12v16TypedHistoryArchiveAndBlockedCancellationSurviveRestore() = isolated {
        val account = event(OpenAccount("Wallet",2000))
        val start = event(Start(50000))
        val period = Period(start.day,start.day)
        save(home().command(add = listOf(account,start,event(Move(mapOf(CASH to 10000L),account.id)),
            event(Move(mapOf(account.id to 1500L),CASH)),event(External(account.id,9000,FlowKind.Withdrawal)),
            event(External(account.id,9000,FlowKind.Deposit)))))
        suspend fun RoomLedger.rejectCancellation() {
            val h = home()
            val cancel = h.command(remove = budgetEntries(h.recent,h.today).map { it.entry.id },reason = "Cancel")
            val error = runCatching { save(cancel) }.exceptionOrNull()
            assertTrue(error is IllegalArgumentException && money(7000) in error.message.orEmpty())
            assertEquals(h,home())
            assertEquals(10500,h.position.balance(account.id))
        }
        rejectCancellation()
        val other = event(OpenAccount("Transport",10000))
        val custom = Category(newId(),"Loan Repayments")
        val borrow = event(Loan("Sam",1000,Direction.IOwe))
        val purchase = event(Purchase(10000,mapOf(CASH to 2000L,other.id to 5000L),
            contributions = listOf(PersonAmount("Jo",3000)),category = custom.id,categorySnapshot = custom))
            .copy(note = "Loan repayment • receipt")
        val paid = event(Repay(borrow.id,1000,account = other.id))
        val catalog = Catalog(categories = listOf(custom))
        save(home().command(add = listOf(other,event(ChangeCatalog(catalog)),borrow,purchase,paid)))
        save(home().command(add = listOf(event(ChangeCatalog(catalog.copy(categories = listOf(custom.copy(name = "Meals"))))),
            event(UpdateAccount(other.id,"Transport",true)))))
        val archived = home()
        val debit = archived.command(add = listOf(event(External(other.id,1,FlowKind.Withdrawal))))
        assertTrue(runCatching { save(debit) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(archived,home())
        save(home().command(add = listOf(event(UpdateAccount(other.id,"Transport",false)))))
        val labelEdit = purchase.copy(note = "Loan repayment • corrected")
        save(home().command(replace = listOf(labelEdit),reason = "Note"))
        val before = home()
        val key = newId().toCharArray()
        val clock = Clock.fixed(noon,zone)
        val file = File.createTempFile("ledger",".gasta",context.cacheDir)
        val otherName = "clean-${newId()}.db"
        try {
            val exported = LedgerBackups(this,clock).export(key)
            RoomLedger.open(context,clock,otherName).use { fresh ->
                assertEquals(0,fresh.home().position.holdings)
                val backups = LedgerBackups(fresh,clock)
                backups.restore(backups.preview(exported,key),exported,key) {
                    file.writeBytes(it)
                    file.readBytes()
                }
            }
            RoomLedger.open(context,clock,otherName).use { restored ->
                assertEquals(before.position,restored.home().position)
                assertEquals(before.recent,restored.home().recent)
                restored.rejectCancellation()
                assertEquals(2,restored.changes(purchase.id).size)
                assertEquals(labelEdit,restored.detail(purchase.id)?.entry)
                assertEquals("Meals",restored.home().position.catalog.category(custom.id)?.name)
                val selected = period.copy(account = other.id)
                assertEquals(listOf(paid.id,purchase.id,other.id),restored.read(selected,20).map { it.entry.id })
                val annual = restored.report(Period("2027-01-01","2027-12-31"))
                assertEquals(report(period).totals,annual.totals)
                assertEquals(annual.totals,restored.report(Period("2027-01-01","2027-01-31")).totals)
                assertEquals(7000,annual.categories.getValue(SpendingCategory.Custom(custom.id)))
                assertEquals(7000,annual.spending)
                assertEquals(1000,annual.principalPaid)
                assertEquals(2000,annual.sources.getValue(CASH).purchasePayments)
                assertEquals(8000,annual.outflow - 9000)
                val undo = restored.home().command(remove = listOf(purchase.id),reason = "Remove")
                restored.interruptThenRetry(undo)
                assertEquals(0,restored.report(period).spending)
                assertEquals(1000,restored.report(period).principalPaid)
                assertEquals(9000,restored.home().position.balance(other.id))
            }
        } finally {
            file.delete()
            context.deleteDatabase(otherName)
            key.fill(0.toChar())
        }
    }
}
