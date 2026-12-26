package com.ggervzsss.gasta.app.loans

import org.junit.Assert.*
import org.junit.Test

class ChargeDistributionTest {
    @Test fun redistributeCentsIndependentlyAroundLockedDates() {
        assertEquals(listOf(333L, 0L, 333L, 334L), distributeColumn(1000, listOf(null, "0", null, null)))
        assertEquals(listOf(250L, 500L, 250L), distributeColumn(1000, listOf(null, "5", null)))
        assertNull(distributeColumn(100, listOf("1.01", null)))
        assertNull(distributeColumn(100, listOf("0.01", "0.80")))
        assertNull(distributeColumn(100, listOf("bad", null)))
    }
}
