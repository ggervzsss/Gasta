package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class BudgetTimeTest {
    private fun instant(local: String, zone: String = "Asia/Manila") =
        LocalDateTime.parse(local).atZone(ZoneId.of(zone)).toInstant()

    @Test
    fun v07NewYearUsesManilaEvenWhenTravelling() {
        val december = LocalDate.of(2027, 12, 31)
        val january = LocalDate.of(2028, 1, 1)
        val boundary = Instant.parse("2027-12-31T20:00:00Z")
        listOf(
            instant("2027-12-31T23:59"), instant("2028-01-01T00:00"),
            instant("2028-01-01T00:05"), instant("2028-01-01T03:59"),
            instant("2028-01-01T04:59:59", "Asia/Tokyo"), boundary.minusNanos(1)
        ).forEach {
            assertEquals(december, budgetDay(it))
            assertEquals(boundary, nextBoundary(it))
        }
        listOf(
            instant("2028-01-01T04:00"), instant("2028-01-01T05:00", "Asia/Tokyo"),
            instant("2028-01-02T03:59"), boundary
        ).forEach {
            assertEquals(january, budgetDay(it))
            assertEquals(instant("2028-01-02T04:00"), nextBoundary(it))
        }
    }

    @Test
    fun leapDaysAndOverseasDstNeverMoveTheBoundary() {
        repeat(1461) { index ->
            val date = LocalDate.of(2026, 1, 1).plusDays(index.toLong())
            val start = date.minusDays(1).atTime(20, 0).toInstant(java.time.ZoneOffset.UTC)
            assertEquals(date.minusDays(1), budgetDay(start.minusNanos(1)))
            assertEquals(date, budgetDay(start))
            assertEquals(start.plusSeconds(86400), nextBoundary(start))
            val inNewYork = start.atZone(ZoneId.of("America/New_York"))
            assertEquals(date, budgetDay(inNewYork.toInstant()))
        }
    }
}
