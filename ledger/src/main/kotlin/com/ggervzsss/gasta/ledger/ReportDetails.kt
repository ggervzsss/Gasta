package com.ggervzsss.gasta.ledger

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

/** A receipt may contribute to several measures. Never add principal to personal spending. */
enum class ReportLine {
    Net, Gross, General, Refunds, In, Out, Transfers, Income, PrincipalPaid, PrincipalReceived,
    InterestPaid, InterestReceived, FinancingFees, Gifts, Losses, Movements, Source,
    Base, Carry, Adjustment, Moved, Returned, Used, OtherCash;

    fun contribution(row: Posted): Long? = with(row.effect) {
        val action = row.entry.action
        val cash = changes[CASH]
        when (this@ReportLine) {
            Net -> if (spending > 0 || refund > 0) Math.subtractExact(spending, refund) else null
            Gross -> spending.takeIf { it > 0 }
            General -> row.spendingParts()[SpendingCategory.General]
            Refunds -> refund.takeIf { it > 0 }
            In -> inflow.takeIf { it > 0 }
            Out -> outflow.takeIf { it > 0 }
            Transfers -> transfer.takeIf { it > 0 }
            Income -> income.takeIf { it > 0 }
            PrincipalPaid -> principalPaid.takeIf { it > 0 }
            PrincipalReceived -> principalReceived.takeIf { it > 0 }
            InterestPaid -> row.spendingParts()[SpendingCategory.Interest]
            FinancingFees -> financingFees.takeIf { it > 0 }
            InterestReceived -> income.takeIf { action is Repay && it > 0 }
            Gifts -> spending.takeIf { action is CloseDebt && it > 0 }
            Losses -> loss.takeIf { it > 0 }
            Movements -> if (personal.isNotEmpty() && !opening) Math.subtractExact(inflow, outflow) else null
            Source -> if (personal.isNotEmpty()) 0L else null
            Base -> if (action is Start) cash ?: 0L else null
            Carry -> cash.takeIf { action is Claim }
            Adjustment -> cash.takeIf { action is External }
            Moved -> cash.takeIf { action is Move }
            Returned -> cash.takeIf { action is Refund }
            Used -> if (action is Purchase) cash?.let(Math::negateExact) else null
            OtherCash -> cash.takeUnless {
                action is Start || action is Claim || action is External || action is Move ||
                    action is Refund || action is Purchase
            }
        }
    }
}

data class BudgetTotals(
    val days: Int = 0,
    val base: Long = 0,
    val carry: Long = 0,
    val adjustment: Long = 0,
    val moved: Long = 0,
    val returned: Long = 0,
    val used: Long = 0,
    val other: Long = 0,
) {
    val available get() = listOf(base, carry, adjustment, moved, returned, other).total()
    val unused get() = Math.subtractExact(available, used)
    val averageBase get() = if (days == 0) null else base.toBigDecimal()
        .divide(days.toBigDecimal(), 0, RoundingMode.HALF_UP).longValueExact()

    internal fun add(row: Posted): BudgetTotals {
        if (CASH !in row.effect.changes && row.entry.action !is Start) return this
        fun plus(before: Long, line: ReportLine) = Math.addExact(before, line.contribution(row) ?: 0L)
        return BudgetTotals(
            days + if (row.entry.action is Start) 1 else 0,
            plus(base, ReportLine.Base), plus(carry, ReportLine.Carry), plus(adjustment, ReportLine.Adjustment),
            plus(moved, ReportLine.Moved), plus(returned, ReportLine.Returned), plus(used, ReportLine.Used),
            plus(other, ReportLine.OtherCash),
        )
    }
}

enum class ReportUnit {
    Day, Week, Month, Year;
    fun first(date: LocalDate): LocalDate = when (this) {
        Day -> date
        Week -> date.minusDays((date.dayOfWeek.value % 7).toLong())
        Month -> date.withDayOfMonth(1)
        Year -> date.withDayOfYear(1)
    }

    fun move(date: LocalDate, count: Long): LocalDate = when (this) {
        Day -> date.plusDays(count)
        Week -> first(date).plusWeeks(count)
        Month -> first(date).plusMonths(count)
        Year -> first(date).plusYears(count)
    }

    fun period(date: LocalDate, today: LocalDate): Period {
        val start = first(date)
        require(start <= today)
        return Period(start.toString(), minOf(today, move(date, 1).minusDays(1)).toString())
    }

    /** Compare an incomplete period to the same elapsed dates, clamped to the previous period. */
    fun previous(date: LocalDate, today: LocalDate): Period {
        val start = first(date)
        val before = move(start, -1)
        val end = if (move(start, 1).minusDays(1) <= today) start.minusDays(1)
            else if (this == Year) today.minusYears(1)
            else minOf(start.minusDays(1), before.plusDays(today.toEpochDay() - start.toEpochDay()))
        return Period(before.toString(), end.toString())
    }
}

fun percentage(part: Long, total: Long): String {
    if (total <= 0L) return "—"
    return BigDecimal.valueOf(part).movePointRight(2).divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP)
        .stripTrailingZeros().toPlainString() + "%"
}

val Measures.cashFlow get() = Math.subtractExact(inflow, outflow)

fun Position.totalOwed(direction: Direction) = debts.values.filter { it.direction == direction }.map { it.due }.total()
