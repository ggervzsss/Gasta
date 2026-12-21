package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private val manila = ZoneId.of("Asia/Manila")
private val cutoff = LocalTime.of(4, 0)

/** The device zone is used for display only. Reports and balances share one Manila date. */
fun budgetDay(instant: Instant): LocalDate {
    val local = instant.atZone(manila)
    val date = local.toLocalDate()
    return if (local.toLocalTime() < cutoff) date.minusDays(1) else date
}

/** Strictly later than the supplied instant, even when called at exactly 04:00. */
fun nextBoundary(instant: Instant): Instant =
    budgetDay(instant).plusDays(1).atTime(cutoff).atZone(manila).toInstant()
