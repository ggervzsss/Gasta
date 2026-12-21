package com.ggervzsss.gasta.ledger

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {
    @Test
    fun preciseInputAndSignedDisplay() {
        assertEquals(0L, parsePesos("0"))
        assertEquals(1L, parsePesos(".01"))
        assertEquals(10L, parsePesos("0.1"))
        assertEquals(1200L, parsePesos("0012.00"))
        assertEquals(Long.MAX_VALUE, parsePesos("92233720368547758.07"))
        assertEquals("₱0.00", money(0))
        assertEquals("₱0.05", money(5))
        assertEquals("₱1,234.56", money(123456))
        assertEquals("−₱0.15", money(-15))
        assertEquals("−₱92,233,720,368,547,758.08", money(Long.MIN_VALUE))
        assertEquals("₱92,233,720,368,547,758.07", money(Long.MAX_VALUE))
    }

    @Test
    fun rejectSignedAmbiguousOrIncompleteAmounts() {
        listOf(
            "", " ", ".", "1.", "₱", "₱.", "1.005", "1.2.3", "1,25", "1 2", "3e2", "-5",
            "+2", "NaN", "1_000", "92233720368547758.08", "1".repeat(129)
        ).forEach { input ->
            assertThrows(input, IllegalArgumentException::class.java) { parsePesos(input) }
            assertThrows(input, IllegalArgumentException::class.java) { calculate(input) }
        }
    }

    @Test
    fun exactIntermediateValuesWithSingleHalfUpRounding() {
        mapOf(
            "50+35" to Calculation(8500, false),
            ".1 + .20" to Calculation(30, false),
            "7−8+3 × 4 /2" to Calculation(500, false),
            "2÷3×3" to Calculation(200, false),
            "10/2/5" to Calculation(100, false),
            ".01 / 2 + .01 / 2" to Calculation(1, false),
            "₱1,200.50 / 2" to Calculation(60025, false),
            "1/8" to Calculation(13, true),
            "1/3" to Calculation(33, true),
            "2/3" to Calculation(67, true),
            ".01/3" to Calculation(0, true),
            "92233720368547758.07*3/3" to Calculation(Long.MAX_VALUE, false)
        ).forEach { (input, expected) -> assertEquals(input, expected, calculate(input)) }
    }

    @Test
    fun malformedAndOutOfRangeExpressionsAreNeverPayable() {
        listOf(
            "50+", "2--1", "2+-1", "10/0", "1÷.00", "0/0", "2*.001", "1×-2",
            "0-.01/3", "50+1.", "50+1.000", "1 0+4", "2₱3", "1,,000", "1,23,000",
            "2 + (4 + 3)", "92233720368547758.07+.01", "92233720368547758.07+.01/2",
            "92233720368547758.08/2", List(33) { "1" }.joinToString("+")
        ).forEach { input ->
            assertThrows(input, IllegalArgumentException::class.java) { calculate(input) }
        }
    }

    @Test
    fun totalsRejectOverflowOfEitherSign() {
        assertEquals(0L, emptyList<Long>().total())
        assertEquals(-1L, listOf(Long.MIN_VALUE, Long.MAX_VALUE).total())
        assertThrows(ArithmeticException::class.java) { listOf(Long.MAX_VALUE, 1L).total() }
        assertThrows(ArithmeticException::class.java) { listOf(Long.MIN_VALUE, -1L).total() }
    }

    @Test
    fun v09EqualSplitAndV32RefundSharesRespectRecordedOrder() {
        assertEquals(listOf(3334L, 3333L, 3333L), splitEqually(10000, 3))
        assertEquals(listOf(1L, 1L, 0L, 0L), splitEqually(2, 4))
        assertEquals(listOf(3000L, 2000L), proportional(5000, listOf(12000, 8000)))
        assertEquals(listOf(1L, 0L, 0L), proportional(1, listOf(3, 3, 2)))
        assertEquals(listOf(0L, 1L, 0L), proportional(1, listOf(1, 3, 0)))
        assertEquals(listOf(0L, 0L), proportional(0, listOf(0, 3)))
        assertEquals(
            splitEqually(Long.MAX_VALUE, 2),
            proportional(Long.MAX_VALUE, listOf(Long.MAX_VALUE, Long.MAX_VALUE))
        )
    }

    @Test
    fun rejectInvalidAllocations() {
        assertThrows(IllegalArgumentException::class.java) { splitEqually(100, 0) }
        assertThrows(IllegalArgumentException::class.java) { splitEqually(-1, 2) }
        assertThrows(IllegalArgumentException::class.java) { proportional(1, emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { proportional(1, listOf(0, 0)) }
        assertThrows(IllegalArgumentException::class.java) { proportional(1, listOf(2, -1)) }
        assertThrows(IllegalArgumentException::class.java) { proportional(-1, listOf(2, 1)) }
    }

    @Test
    fun randomizedRoundTripsAndDivisionAgainstDecimalArithmetic() {
        val random = Random(298)
        repeat(1000) {
            val cents = random.nextLong(Long.MAX_VALUE)
            val divisor = random.nextLong(1, 100)
            val expected = BigDecimal.valueOf(cents).divide(BigDecimal.valueOf(divisor), 0, RoundingMode.HALF_UP)
            val formatted = money(cents)
            assertEquals(Calculation(cents, false), calculate(formatted))
            assertEquals(
                Calculation(expected.longValueExact(), cents % divisor != 0L),
                calculate("$formatted/$divisor")
            )
        }
    }

    @Test
    fun randomizedSplitsConserveEveryCentavoAndRespectRefundCaps() {
        val random = Random(901)
        repeat(1000) {
            val count = random.nextInt(1, 18)
            val remaining = List(count) { random.nextLong(1, 1_000_000) }
            val cents = random.nextLong(remaining.total() + 1)
            val refund = proportional(cents, remaining)
            assertEquals(cents, refund.total())
            assertTrue(refund.indices.all { refund[it] in 0..remaining[it] })
            val equal = splitEqually(cents, count)
            assertEquals(cents, equal.total())
            assertEquals(equal, proportional(cents, List(count) { 1L }))
        }
    }
}
