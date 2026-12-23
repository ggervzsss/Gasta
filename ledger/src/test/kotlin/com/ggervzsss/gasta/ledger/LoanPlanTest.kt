package com.ggervzsss.gasta.ledger

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class LoanPlanTest {
    @Test fun customWeeklyAndMonthlyAmountsKeepTheOldWireFormatForEqualSchedules() {
        val json = kotlinx.serialization.json.Json { encodeDefaults = true }
        val old = """{"first":"2028-01-31","count":3,"total":100,"weekly":false}"""
        val equal = json.decodeFromString(Installments.serializer(), old)
        assertEquals(old, json.encodeToString(Installments.serializer(), equal))
        for (weekly in listOf(false, true)) {
            val plan = equal.copy(weekly = weekly, amounts = listOf(17, 55, 28))
            val encoded = json.encodeToString(Installments.serializer(), plan)
            assertEquals(plan, json.decodeFromString(Installments.serializer(), encoded))
            val dates = plan.dates(68)
            assertEquals(listOf(0L, 40L, 28L), dates.map { it.remaining })
            assertEquals(if (weekly) "2028-02-14" else "2028-03-31", dates.last().date.toString())
        }
        val revised = Installments("2028-02-29", 2, 100, amounts = listOf(20, 80), preferredDay = 31)
        assertEquals("2028-03-31", revised.dates(100).last().date.toString())
        for (bad in listOf(listOf(100L), listOf(0L, 50L, 50L), listOf(30L, 40L, 29L), listOf(1L, 1L, 99L))) {
            assertThrows(IllegalArgumentException::class.java) { equal.copy(amounts = bad).dates(100) }
        }
        assertThrows(ArithmeticException::class.java) {
            equal.copy(amounts = listOf(Long.MAX_VALUE, 1L, 1L)).dates(100)
        }
    }

    @Test fun locksAreOptionalOrderedPaymentNumbersAndDoNotChangePostedAmounts() {
        val json = kotlinx.serialization.json.Json { encodeDefaults = true }
        val old = """{"first":"2028-01-31","count":3,"total":100,"weekly":false,"amounts":[17,55,28]}"""
        val plan = json.decodeFromString(Installments.serializer(), old)
        assertEquals(old, json.encodeToString(Installments.serializer(), plan))
        val locked = plan.copy(locked = listOf(1, 3))
        val encoded = json.encodeToString(Installments.serializer(), locked)
        assertEquals(locked, json.decodeFromString(Installments.serializer(), encoded))
        assertEquals(plan.dates(68), locked.dates(68))
        for (bad in listOf(listOf(0), listOf(4), listOf(2, 2), listOf(3, 1))) {
            assertThrows(IllegalArgumentException::class.java) { plan.copy(locked = bad).dates(100) }
        }
    }

    @Test fun datesUseOriginalMonthEndAndDeterministicCentavos() {
        val plan = Installments("2028-01-31",3,100)
        assertEquals(listOf("2028-01-31","2028-02-29","2028-03-31"),plan.dates(100).map { it.date.toString() })
        assertEquals(listOf(34L,33L,33L),plan.dates(100).map { it.remaining })
        assertEquals(listOf(0L,17L,33L),plan.dates(50).map { it.remaining })
    }

    @Test fun groupPaymentHasOneMovementAndRetainsComponentOwnership() {
        val j = Journal(newId())
        val instant = Instant.parse("2027-02-01T12:00:00Z")
        fun home() = Dashboard(j.cursor,"2027-02-01",emptyList())
        fun record(action: Action): String {
            val e = Entry(action,instant.toEpochMilli(),"Asia/Manila")
            j.post(home().command(add = listOf(e)),instant)
            return e.id
        }
        record(Start(10000))
        val first = record(Loan("A",3000,Direction.IOwe))
        val next = record(Loan("A",4000,Direction.IOwe))
        val wrong = record(Loan("A",4000,Direction.OwedToMe))
        assertThrows(IllegalArgumentException::class.java) { record(BundleLoans(listOf(first,wrong))) }
        record(BundleLoans(listOf(first,next)))
        val parts = home().position.loanComponents(first).principalParts(5000)
        assertEquals(mapOf(first to 3000L,next to 2000L),parts)
        val repayment = record(Repay(first,5000,100,CASH,components=parts))
        assertEquals(4900,home().position.available)
        assertEquals(100,j.find(repayment)!!.effect.spending)
        record(BundleLoans(listOf(first,next),true))
        assertEquals(0,home().position.debts.getValue(first).due)
        assertEquals(2000,home().position.debts.getValue(next).due)
        assertNull(home().position.debts.getValue(first).bundle)
        j.post(home().command(remove=listOf(repayment),reason="Undo combined repayment"),instant)
        assertEquals(10000,home().position.available)
    }
}
