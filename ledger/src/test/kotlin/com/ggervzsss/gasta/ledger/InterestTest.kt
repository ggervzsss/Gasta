package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class InterestTest {
    @Test fun tieredEstimatesRespectLeapDaysAndFractionalCarry() {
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
        assertEquals(100,p.accounts.getValue(wallet).interest!!.estimate)
        val credit = InterestCredit(wallet,"2027-01-01",99)
        put(now,credit)
        assertEquals(3660099,j.cursor.position.balance(wallet))
        assertThrows(IllegalArgumentException::class.java) { put(now,credit) }
        put(now,SetInterest(wallet,rates,false))
        val plan = j.cursor.position.accounts.getValue(wallet).interest!!
        assertEquals(0,plan.until(LocalDate.parse("2028-01-01"),3660099).estimate)
    }
}
