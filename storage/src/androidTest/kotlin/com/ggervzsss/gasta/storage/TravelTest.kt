package com.ggervzsss.gasta.storage

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ggervzsss.gasta.ledger.*
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TravelTest {
    private val manila = ZoneId.of("Asia/Manila")
    private val tokyo = ZoneId.of("Asia/Tokyo")
    private val boundary = Instant.parse("2027-12-31T20:00:00Z")
    private val times = listOf(-14460L,-14400L,-14100L,-60L,0L,86340L)
    private val december = Period("2027-12-31","2027-12-31")
    private val january = Period("2028-01-01","2028-01-01")

    @Test fun v07NewYearFromBothLocalZonesWithLaterActivityAndColdRestarts() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (delayed in listOf(true,false)) {
            val name = "travel-${newId()}.db"
            fun open(at: Instant, zone: ZoneId) = RoomLedger.open(context,Clock.fixed(at,zone),name)
            val first = boundary.minusSeconds(15000)
            val last = boundary.plusSeconds(86340)
            val account = Entry(OpenAccount("Wallet",10000),first.toEpochMilli(),manila.id)
            val entries = (times.map { it to manila } + listOf(-1L to tokyo,0L to tokyo))
                .sortedBy { it.first }.map { (seconds,zone) ->
                    Entry(Purchase(100,mapOf(account.id to 100L)),boundary.plusSeconds(seconds).toEpochMilli(),zone.id)
                }
            try {
                open(first,manila).use {
                    it.save(it.home().command(add = listOf(account,Entry(Start(700),first.toEpochMilli(),manila.id))))
                }
                for (entry in entries) {
                    val now = if (delayed) last else Instant.ofEpochMilli(entry.at)
                    open(now,ZoneId.of(entry.zone)).use { store ->
                        val h = store.home()
                        if (now >= boundary) assertEquals(mapOf(december.from to 700L),h.position.pending)
                        val save = h.command(add = listOf(entry))
                        store.save(save)
                        store.save(save)
                    }
                }
                for (zone in listOf(tokyo,manila)) open(last,zone).use { store ->
                    val before = store.home()
                    assertEquals(january.from,before.today)
                    assertEquals(9200,before.position.balance(account.id))
                    assertEquals(mapOf(december.from to 700L),before.position.pending)
                    assertEquals(500,store.report(december).spending)
                    assertEquals(300,store.report(january).spending)
                    assertEquals(entries.toSet(),(store.read(december,40)+store.read(january,40))
                        .map { it.entry }.filter { it.action is Purchase }.toSet())
                    val future = Entry(Purchase(1,mapOf(account.id to 1L)),last.plusSeconds(1).toEpochMilli(),zone.id)
                    assertTrue(runCatching {
                        store.save(before.command(add = listOf(future)))
                    }.exceptionOrNull() is IllegalArgumentException)
                    assertEquals(before,store.home())
                }
            } finally {
                context.deleteDatabase(name)
            }
        }
    }
}
