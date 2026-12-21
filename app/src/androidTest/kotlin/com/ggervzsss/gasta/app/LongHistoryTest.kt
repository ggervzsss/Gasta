package com.ggervzsss.gasta.app

import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.RoomLedger
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises paging and timeline replay with three years in a separate, disposable database. */
@RunWith(AndroidJUnit4::class)
class LongHistoryTest {
    @Test fun v16FullJournalIncludesTransactionsOutsideTheFirstPage() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assertEquals("com.ggervzsss.gasta.app.debug",context.packageName)
        val db = "scale-${newId()}.db"
        val zone = ZoneId.of("Asia/Manila")
        val first = Instant.parse("2027-01-01T04:00:00Z")
        val clock = Clock.fixed(first.plusSeconds(1095L * 86400 + 300),zone)
        val opening = Entry(OpenAccount("Wallet",100000000L),first.toEpochMilli(),zone.id)
        val all = Period("2027-01-01","2029-12-31")
        var expected = 0L
        var correction: Entry? = null
        fun timed(label: String, ms: Long) {
            instrumentation.sendStatus(2,Bundle().apply { putString("stream","\n$label · $ms ms\n") })
        }
        try {
            timed("Write 4384 purchases", measureTimeMillis {
                RoomLedger.open(context,clock,db).use { store ->
                    store.save(store.home().command(add = listOf(opening)))
                    repeat(1096) { day ->
                        val items = List(4) { slot ->
                            val amount = 101L + day % 100 + slot
                            expected += amount
                            val stamp = first.plusSeconds(86400L * day + slot + 1)
                            Entry(Purchase(amount,mapOf(opening.id to amount),category = "food"),stamp.toEpochMilli(),zone.id)
                        }
                        if (day == 0) correction = items.first()
                        store.save(store.home().command(add = items))
                    }
                }
            })
            RoomLedger.open(context,clock,db).use { store ->
                timed("Reopen and read Home", measureTimeMillis {
                    val home = store.home()
                    assertEquals(4,home.recent.size)
                    assertEquals(100000000L - expected,home.position.balance(opening.id))
                })
                val last = store.read(all,40)
                assertEquals(40,last.size)
                assertEquals(1,store.read(all,40,4384).size)
                timed("Aggregate 36 months", measureTimeMillis {
                    val report = store.report(all)
                    assertEquals(36,report.monthly.size)
                    assertEquals(1096,report.dayCount())
                    assertEquals(expected,report.spending)
                    assertEquals(expected,report.monthly.values.map { it.spending }.total())
                    assertEquals(expected,report.sources.getValue(opening.id).outflow)
                    assertEquals(expected,report.categories.getValue(SpendingCategory.Custom("food")))
                })
                val entry = requireNotNull(correction)
                val revised = entry.copy(action = Purchase(100L,mapOf(opening.id to 100L),category = "food"))
                val cmd = store.home().command(replace = listOf(revised),reason = "One-centavo correction")
                timed("Correct oldest transaction", measureTimeMillis { store.save(cmd) })
                store.save(cmd)
                assertEquals(2,store.changes(entry.id).size)
                assertEquals(last,store.read(all,40))
                assertEquals(expected - 1,store.report(all).spending)
                assertEquals(100000001L - expected,store.home().position.balance(opening.id))
            }
        } finally { context.deleteDatabase(db) }
        Unit
    }
}
