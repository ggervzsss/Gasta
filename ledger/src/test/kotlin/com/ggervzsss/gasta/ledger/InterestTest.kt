package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class InterestTest {
    @Test fun upgradedHeaderAndJournalReplayAgreeAfterNewMovements() {
        val old = Journal(newId(), legacySnapshot = true)
        val current = Journal(old.cursor.generation)
        val start = Instant.parse("2026-01-01T04:00:00Z")
        val bank = Entry(OpenAccount("Savings", 20_000_000_000L), start.toEpochMilli(), "UTC")
        val rates = RateTiers(325, 100_000_000, 375, 2000)
        fun put(day: Long, action: Action) {
            val now = start.plusSeconds(day * 86400)
            val entry = if (action is OpenAccount) bank else Entry(action, now.toEpochMilli(), "UTC")
            val command = Dashboard(current.cursor, budgetDay(now).toString(), emptyList()).command(add = listOf(entry))
            assertTrue(old.post(command, now))
            assertTrue(current.post(command, now))
        }
        put(0, bank.action)
        put(0, SetInterest(bank.id, rates, true))
        put(1, InterestCredit(bank.id, "2026-01-01", 0))
        put(2, UpdateAccount(bank.id, "Savings", true))
        put(4, UpdateAccount(bank.id, "Savings", false))
        put(5, SetInterest(bank.id, rates, true))
        put(365, External(bank.id, 71, FlowKind.Deposit))
        assertTrue(old.cursor.position.accounts.getValue(bank.id).interest!!.estimate > 0L)
        assertEquals(current.cursor, old.cursor.withoutEstimates())
        old.finishLegacyImport()
        put(730, External(bank.id, 72, FlowKind.Deposit))
        assertEquals(current.cursor, old.cursor)
        assertEquals(20_000_000_143L, old.cursor.position.balance(bank.id))
        assertEquals(0L, old.cursor.position.accounts.getValue(bank.id).interest!!.estimate)
    }

    @Test fun legacyChecksumsRespectLeapDaysAndFractionalCarry() {
        val start = LocalDate.of(2028,1,1)
        val plan = InterestState(RateTiers(500,10000,250,2000),start.toString(),true)
        val year = plan.until(start.plusYears(1),20000)
        assertEquals(600,year.estimate)
        assertEquals(0,year.fraction)
        assertEquals(1,plan.until(start.plusDays(1),20000).estimate)
        var daily = plan
        repeat(366) { daily = daily.until(start.plusDays(it+1L),20000) }
        assertEquals(year,daily)
        assertEquals(1200,year.until(start.plusYears(2),20000).estimate)
    }

    @Test fun v12BankMidnightPrecedesRolloverNoDuplicateCredit() {
        val j = Journal(newId())
        val before = Instant.parse("2027-01-01T15:59:59Z")
        val now = before.plusSeconds(1)
        val day = budgetDay(now).toString()
        fun put(instant: Instant, a: Action): Entry {
            val entry = Entry(a,instant.toEpochMilli(),"Asia/Manila")
            val cmd = Dashboard(j.cursor,day,emptyList()).command(add = listOf(entry))
            assertTrue(j.post(cmd,instant))
            assertFalse(j.post(cmd,instant))
            return entry
        }
        val wallet = put(before,OpenAccount("Bank",3650000)).id
        val rates = RateTiers(100,5000000,50,0)
        put(before,SetInterest(wallet,rates,true))
        put(now, External(wallet,10000,FlowKind.Deposit))
        val p = j.cursor.position
        assertEquals(0L,p.accounts.getValue(wallet).interest!!.estimate)
        val credit = InterestCredit(wallet,"2027-01-01",99)
        put(now,credit)
        assertEquals(3660099,j.cursor.position.balance(wallet))
        assertThrows(IllegalArgumentException::class.java) { put(now,credit) }
        put(now,SetInterest(wallet,rates,false))
        val plan = j.cursor.position.accounts.getValue(wallet).interest!!
        assertFalse(plan.enabled)
        assertEquals(0L, plan.estimate)
    }
}
