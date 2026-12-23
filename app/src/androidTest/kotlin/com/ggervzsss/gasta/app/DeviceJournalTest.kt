package com.ggervzsss.gasta.app

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.RoomLedger
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Each scenario owns disposable files. No access to the displayed ledger. */
@RunWith(AndroidJUnit4::class)
class DeviceJournalTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val zone = ZoneId.of("Asia/Manila")
    private val first = Instant.parse("2026-12-31T20:05:00Z")
    private val next = Instant.parse("2027-01-04T20:00:00Z")
    private fun at(action: Action, time: Instant = first) = Entry(action, time.toEpochMilli(), zone.id)
    private fun open(db: String, instant: Instant = first) = RoomLedger.open(context,Clock.fixed(instant,zone),db)

    private fun isolated(block: suspend (String) -> Unit) = runBlocking {
        assertEquals(expectedTestTarget(),context.packageName)
        val db = "audit-${newId()}.db"
        try { block(db) } finally { context.deleteDatabase(db) }
    }

    @Test fun v04v22ExactlyOneCarryAndNoPartialAllocationOnAnyRoute() = isolated { db ->
        val wallet = at(OpenAccount("Wallet",0))
        open(db).use { store ->
            store.save(store.home().command(add = listOf(wallet,at(Start(10000)))))
        }
        val stale = open(db,next).use { store -> store.home().setup(next,zone,50000) }
        val credit = open(db,next).use { store ->
            val save = store.home().command(add = listOf(at(Claim("2027-01-01",wallet.id,6000),next)))
            store.save(save)
            save
        }
        open(db,next).use { store ->
            store.save(credit)
            val before = store.home()
            assertEquals(6000,before.position.balance(wallet.id))
            assertEquals(4000,before.position.pending.values.total())
            assertTrue(runCatching { store.save(stale) }.exceptionOrNull() is IllegalArgumentException)
            for (start in listOf(Start(50000),Start(0,mapOf(wallet.id to 1L)))) {
                val short = before.command(add = listOf(at(start,next),at(Claim("2027-01-01",CASH,3999),next)))
                assertTrue(runCatching { store.save(short) }.exceptionOrNull() is IllegalArgumentException)
                assertEquals(before,store.home())
            }
            val attempts = List(2) { before.setup(next,zone,50000) }
            val results = coroutineScope {
                attempts.map { command -> async(Dispatchers.IO) { runCatching { store.save(command) } } }.awaitAll()
            }
            assertEquals(1,results.count { it.isSuccess })
            assertEquals(1,results.count { it.exceptionOrNull() is IllegalArgumentException })
            assertEquals(54000,store.home().position.cash)
            assertEquals(60000,store.home().position.holdings)
            assertTrue(store.home().position.pending.isEmpty())
            assertEquals(2,store.claims("2027-01-01").size)
            assertEquals(0,store.report(Period("2027-01-01","2027-01-05")).spending)
        }
    }

    @Test fun v18CommitBeforeLostRefreshAndConcurrentTransfers() = isolated { db ->
        val wallet = at(OpenAccount("Wallet",5000))
        val item = at(Purchase(8500))
        val original = open(db).use { store ->
            store.save(store.home().command(add = listOf(wallet, at(Start(10000)))))
            val command = store.home().command(add = listOf(item))
            store.save(command)
            command
        }
        open(db).use { store ->
            assertTrue(store.committed(original.id))
            assertEquals(item,store.detail(item.id)?.entry)
            val altered = original.copy(add = listOf(item.copy(action = Purchase(8000))))
            assertTrue(runCatching { store.save(altered) }.exceptionOrNull() is IllegalArgumentException)
            val snapshot = store.home()
            val choices = listOf(5000L,4999L).map { snapshot.command(add = listOf(at(Move(mapOf(wallet.id to it),CASH)))) }
            val results = coroutineScope {
                choices.map { cmd -> async(Dispatchers.IO) { runCatching { store.save(cmd) } } }.awaitAll()
            }
            assertEquals(1,results.count { it.isSuccess })
            assertEquals(1,results.count { it.exceptionOrNull() is IllegalArgumentException })
            assertEquals(6500,store.home().position.holdings)
            store.save(store.home().command(remove = listOf(item.id),reason = "Undo expense"))
            store.save(original)
            assertNull(store.detail(item.id))
            assertEquals(2,store.changes(item.id).size)
            assertEquals(15000,store.home().position.holdings)
        }
    }

    @Test fun v02v26HistoricalOverdraftAndPreservedIndependentPurchase() = isolated { db ->
        val account = at(OpenAccount("Wallet",2000))
        val start = at(Start(50000))
        val outgoing = at(Move(mapOf(CASH to 10000L),account.id))
        val incoming = at(Move(mapOf(account.id to 1500L),CASH))
        val debit = at(External(account.id,9000,FlowKind.Withdrawal))
        val deposit = at(External(account.id,9000,FlowKind.Deposit))
        val dates = Period("2027-01-01","2027-01-01")
        open(db).use { store ->
            store.save(store.home().command(add = listOf(account,start,outgoing,incoming,debit,deposit)))
            val h = store.home()
            val cancel = h.command(remove = budgetEntries(store.read(dates,100),h.today).map { it.entry.id }, reason = "Cancel budget")
            val failed = runCatching { store.preview(cancel) }.exceptionOrNull()
            assertTrue(failed is IllegalArgumentException && failed.message.orEmpty().contains(money(7000)))
            assertTrue(runCatching { store.save(cancel) }.isFailure)
            assertEquals(h,store.home())
            assertEquals(10500,store.home().position.balance(account.id))
            assertEquals(deposit.id,store.matchingMovement(9000).single().entry.id)
            assertEquals(debit.id,store.matchingMovement(-9000).single().entry.id)
        }
        open(db).use { store ->
            assertEquals(10500,store.home().position.balance(account.id))
            val other = at(OpenAccount("GCash",100000))
            store.save(store.home().command(add = listOf(other)))
        }
        open(db,next).use { store ->
            val other = store.home().position.accounts.entries.single { it.value.name == "GCash" }.key
            store.save(store.home().command(add = listOf(
                at(Claim(start.day, account.id, 41500), next), at(Start(0, mapOf(other to 50000L)), next),
            )))
            val independent = at(Purchase(4000,mapOf(other to 4000L)),next)
            store.save(store.home().command(add = listOf(at(Move(mapOf(CASH to 10000L),other),next),
                at(Purchase(8000,mapOf(CASH to 5000L,other to 3000L)),next), independent)))
            val h = store.home()
            assertEquals(53000,h.position.balance(other))
            assertEquals(35000,h.position.cash)
            val cancel = h.command(remove = budgetEntries(h.recent,h.today).map { it.entry.id },reason = "Cancel budget")
            val projected = store.preview(cancel).cursor
            store.save(cancel)
            store.save(cancel)
            assertEquals(projected,store.home().cursor)
            assertFalse(store.home().active)
            assertEquals(96000,store.home().position.balance(other))
            assertEquals(independent,store.detail(independent.id)?.entry)
            assertEquals(4000,store.report(Period(h.today,h.today)).spending)
        }
    }
}
