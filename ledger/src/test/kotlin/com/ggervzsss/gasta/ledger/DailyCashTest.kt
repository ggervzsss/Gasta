package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class DailyCashTest {
    @Test fun summaryCountsOnlyTheCashPortionAndNeverTreatsAReserveAsSpending() {
        val j = Journal(newId())
        val now = Instant.parse("2027-01-02T02:00:00Z")
        val date = budgetDay(now).toString()
        fun post(time: Instant, action: Action): Entry {
            val entry = Entry(action, time.toEpochMilli(), "Asia/Manila")
            j.post(Dashboard(j.cursor, entry.day, emptyList()).command(add = listOf(entry)), time)
            return entry
        }
        val yesterday = now.minusSeconds(86400)
        val bank = post(yesterday, OpenAccount("Bank", 10000)).id
        post(yesterday, Start(2500))
        j.post(Dashboard(j.cursor, date, emptyList()).setup(now, ZoneId.of("Asia/Manila"), 50000), now)
        post(now, External(CASH, 1000, FlowKind.Decrease))
        post(now, Move(mapOf(CASH to 700L), bank))
        post(now, Hold("Transport", 6500L))
        post(now, Purchase(10000, mapOf(CASH to 2500, bank to 7500)))
        val summary = dailyCash(date, j.active().reversed())
        assertEquals(50000L, summary.startingFunds)
        assertEquals(2500L, summary.carried)
        assertEquals(-1700L, summary.adjustments)
        assertEquals(2500L, summary.expenses)
        assertEquals(j.cursor.position.cash, summary.closingCash)
        assertEquals(41800L, j.cursor.position.available)
        assertEquals(Start(50000), summary.opening?.action)
    }
}
