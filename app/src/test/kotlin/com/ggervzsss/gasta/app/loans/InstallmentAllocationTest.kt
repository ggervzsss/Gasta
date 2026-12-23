package com.ggervzsss.gasta.app.loans

import com.ggervzsss.gasta.app.design.decimal
import com.ggervzsss.gasta.ledger.total
import org.junit.Assert.*
import org.junit.Test

class InstallmentAllocationTest {
    @Test fun editingAndUnlockingOnlyRedistributesTheFreeAmounts() {
        val fields = MutableList<String?>(5) { null }
        fun amounts() = distributeInstallments(1_000_000L, fields).amounts
        fields[0] = "3000"
        assertEquals(listOf(300000L, 175000L, 175000L, 175000L, 175000L), amounts())
        fields[1] = "2500"
        assertEquals(listOf(300000L, 250000L, 150000L, 150000L, 150000L), amounts())
        fields[0] = null
        assertEquals(listOf(187500L, 250000L, 187500L, 187500L, 187500L), amounts())
    }

    @Test fun spareCentavosGoToEarliestUnlockedDatesAndEveryPaymentStaysPositive() {
        assertEquals(listOf(34L, 10L, 33L, 33L), distributeInstallments(110, listOf(null, ".10", null, null)).amounts)
        assertEquals(listOf(1L, 1L, 1L), distributeInstallments(3, listOf(null, ".01", null)).amounts)
        assertEquals(listOf(25L, 75L), distributeInstallments(100, listOf(".25", ".75")).amounts)
    }

    @Test fun anIncompleteOrImpossibleDraftCannotBeApplied() {
        listOf("", "1.", "0", ".001", "-1", "1.02", "1.01", "1", "9999999999999999999").forEach {
            assertNotNull(it, distributeInstallments(101, listOf(it, null, null)).problem)
        }
        assertNotNull(distributeInstallments(100, listOf(".25", ".74")).problem)
        assertNotNull(distributeInstallments(Long.MAX_VALUE, listOf(Long.MAX_VALUE.decimal(), ".01")).problem)
    }

    @Test fun allScheduleLengthsConserveTheBalanceEvenAtTheLargestAmount() {
        for (count in 2..120) {
            val fields = List(count) { if (it % 3 == 0) "1.23" else null }
            val result = distributeInstallments(Long.MAX_VALUE, fields)
            assertNull(result.problem)
            assertEquals(Long.MAX_VALUE, result.amounts.total())
            val free = result.amounts.filterIndexed { index, _ -> fields[index] == null }
            assertTrue(free.max() - free.min() <= 1)
            assertTrue(result.amounts.filterIndexed { index, _ -> fields[index] != null }.all { it == 123L })
        }
    }
}
