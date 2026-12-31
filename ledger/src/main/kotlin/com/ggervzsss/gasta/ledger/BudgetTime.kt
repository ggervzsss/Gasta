package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

val MANILA = ZoneId.of("Asia/Manila")
fun bankDate(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(MANILA).toLocalDate()

private val cutoff = LocalTime.of(4, 0)

/** The device zone is used for display only. Reports and balances share one Manila date. */
fun budgetDay(instant: Instant): LocalDate {
    val local = instant.atZone(MANILA)
    val date = local.toLocalDate()
    return if (local.toLocalTime() < cutoff) date.minusDays(1) else date
}

/** Strictly later than the supplied instant, even when called at exactly 04:00. */
fun nextBoundary(instant: Instant): Instant =
    budgetDay(instant).plusDays(1).atTime(cutoff).atZone(MANILA).toInstant()
