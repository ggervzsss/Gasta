package com.ggervzsss.gasta.ledger

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

enum class AverageBasis { Tracked, Calendar, Spending }

/** User category IDs remain distinct even if their names collide with a built-in category. */
sealed interface SpendingCategory {
    data object General : SpendingCategory
    data object Gifts : SpendingCategory
    data object Fees : SpendingCategory
    data object Interest : SpendingCategory
    data class Custom(val id: String) : SpendingCategory
}

/** Use the same key for category totals and drill-down to the contributing entries. */
fun Posted.spendingParts(): Map<SpendingCategory, Long> {
    if (effect.spending == 0L) return emptyMap()
    fun category(id: String?) = id?.takeIf { it.isNotEmpty() }?.let { SpendingCategory.Custom(it) }
        ?: SpendingCategory.General
    return when (val action = entry.action) {
        is Repay, is Loan -> buildMap {
            for ((id, amount) in effect.financed) put(category(id), amount)
            if (effect.financingFees > 0) put(SpendingCategory.Fees, effect.financingFees)
            val interest = effect.spending - effect.financed.values.total() - effect.financingFees
            if (interest > 0) put(SpendingCategory.Interest, interest)
        }
        is Purchase -> mapOf(category(action.category) to effect.spending)
        is CloseDebt -> mapOf(SpendingCategory.Gifts to effect.spending)
        else -> mapOf(SpendingCategory.General to effect.spending)
    }
}

interface Measures {
    val spending: Long
    val refund: Long
    val net: Long get() = Math.subtractExact(spending, refund)
    val outflow: Long
    val inflow: Long
    val transfer: Long
    val principalPaid: Long
    val principalReceived: Long
    val income: Long
    val loss: Long
}

data class Totals(
    override val spending: Long = 0,
    override val refund: Long = 0,
    override val outflow: Long = 0,
    override val inflow: Long = 0,
    override val transfer: Long = 0,
    override val principalPaid: Long = 0,
    override val principalReceived: Long = 0,
    override val income: Long = 0,
    override val loss: Long = 0,
) : Measures {
    internal operator fun plus(other: Totals) = Totals(
        spending = Math.addExact(spending, other.spending),
        refund = Math.addExact(refund, other.refund),
        outflow = Math.addExact(outflow, other.outflow),
        inflow = Math.addExact(inflow, other.inflow),
        transfer = Math.addExact(transfer, other.transfer),
        principalPaid = Math.addExact(principalPaid, other.principalPaid),
        principalReceived = Math.addExact(principalReceived, other.principalReceived),
        income = Math.addExact(income, other.income),
        loss = Math.addExact(loss, other.loss),
    )
}

data class DayReport(val totals: Totals, val budgetSet: Boolean) : Measures by totals {
    val tracked get() = budgetSet || spending > 0
}

/** The purchase portion here includes advances paid for others. It is a subset of outflow. */
data class SourceTotals(
    val opening: Long = 0,
    val inflow: Long = 0,
    val outflow: Long = 0,
    val transferredIn: Long = 0,
    val transferredOut: Long = 0,
    val purchasePayments: Long = 0,
    val movements: Int = 0,
) {
    val movement get() = listOf(inflow, transferredIn, -transferredOut, -outflow).total()
    internal fun add(posted: Posted, change: Long): SourceTotals {
        val effect = posted.effect
        val debit = if (change < 0) Math.negateExact(change) else 0L
        val credit = change.coerceAtLeast(0L)
        return when {
            effect.opening -> copy(opening = Math.addExact(opening, credit))
            effect.transfer > 0 -> {
                // A single Start can combine external money and an internal transfer.
                val fresh = if (credit > 0) effect.inflow else 0L
                copy(
                    inflow = Math.addExact(inflow, fresh),
                    movements = movements + 1,
                    transferredIn = Math.addExact(transferredIn, Math.subtractExact(credit, fresh)),
                    transferredOut = Math.addExact(transferredOut, debit),
                )
            }
            else -> copy(
                movements = movements + 1,
                inflow = Math.addExact(inflow, credit),
                outflow = Math.addExact(outflow, debit),
                purchasePayments = if (posted.entry.action is Purchase) {
                    Math.addExact(purchasePayments, debit)
                } else purchasePayments,
            )
        }
    }
}

@ConsistentCopyVisibility
data class Report internal constructor(
    val from: LocalDate,
    val through: LocalDate,
    val totals: Totals,
    val daily: Map<LocalDate, DayReport>,
    val monthly: Map<YearMonth, Totals>,
    val categories: Map<SpendingCategory, Long>,
    val sources: Map<String, SourceTotals>,
    val budget: BudgetTotals,
    val interestReceived: Long,
    val categoryReceipts: Map<SpendingCategory, Long>,
) : Measures by totals {
    fun dayCount(basis: AverageBasis = AverageBasis.Tracked): Long = when (basis) {
        AverageBasis.Tracked -> daily.values.count { it.tracked }.toLong()
        AverageBasis.Calendar -> through.toEpochDay() - from.toEpochDay() + 1
        AverageBasis.Spending -> daily.values.count { it.spending > 0 }.toLong()
    }

    fun averageReceipt(key: SpendingCategory): Long? {
        val count = categoryReceipts[key] ?: return null
        return BigDecimal.valueOf(categories.getValue(key))
            .divide(BigDecimal.valueOf(count), 0, RoundingMode.HALF_UP).longValueExact()
    }

    /** A missing denominator is displayed as a dash. Ties round away from zero, including refunds. */
    fun average(basis: AverageBasis = AverageBasis.Tracked, net: Boolean = false): Long? {
        val count = dayCount(basis)
        if (count == 0L) return null
        return BigDecimal.valueOf(if (net) this.net else spending)
            .divide(BigDecimal.valueOf(count), 0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    // Chronological iteration resolves ties to the earliest tracked day, including zero-spend days.
    val highestDay get() = daily.entries.asSequence().filter { it.value.tracked }
        .maxByOrNull { it.value.spending }?.key
    val lowestDay get() = daily.entries.asSequence().filter { it.value.tracked }
        .minByOrNull { it.value.spending }?.key
}

/**
 * Feed each effective posting once, from the same ledger revision, including non-expense events.
 * Storage can stream the full selection in bounded batches independent of displayed receipt pages.
 * Memory scales with distinct days, sources and categories. No receipt history is retained.
 */
class ReportBuilder(private val from: LocalDate, private val through: LocalDate) {
    init {
        require(!through.isBefore(from)) { "The end date must follow or match the start date." }
    }

    private var budget = BudgetTotals()
    private var interestReceived = 0L
    private val days = sortedMapOf<LocalDate, DayReport>()
    private val categoryReceipts = mutableMapOf<SpendingCategory, Long>()
    private val categories = mutableMapOf<SpendingCategory, Long>()
    private val sources = mutableMapOf<String, SourceTotals>()

    // History is usually delivered in day order, including simultaneous payments.
    private var lastDate: String? = null
    private var parsed = from

    fun add(posted: Posted) {
        if (posted.entry.day != lastDate) {
            parsed = LocalDate.parse(posted.entry.day)
            lastDate = posted.entry.day
        }
        val day = parsed
        if (day < from || day > through) return
        val effect = posted.effect
        budget = budget.add(posted)
        interestReceived = Math.addExact(interestReceived, ReportLine.InterestReceived.contribution(posted) ?: 0L)
        val amounts = Totals(
            spending = effect.spending, refund = effect.refund, outflow = effect.outflow,
            inflow = effect.inflow, transfer = effect.transfer, principalPaid = effect.principalPaid,
            principalReceived = effect.principalReceived, income = effect.income, loss = effect.loss,
        )
        val previous = days[day]
        days[day] = DayReport(
            totals = previous?.totals?.plus(amounts) ?: amounts,
            budgetSet = previous?.budgetSet == true || posted.entry.action is Start,
        )
        posted.spendingParts().forEach { (key, value) ->
            categoryReceipts[key] = (categoryReceipts[key] ?: 0L) + 1L
            categories[key] = Math.addExact(categories[key] ?: 0L, value)
        }
        effect.personal.forEach { (id, change) ->
            sources[id] = (sources[id] ?: SourceTotals()).add(posted, change)
        }
    }

    fun build(): Report {
        val months = mutableMapOf<YearMonth, Totals>()
        var total = Totals()
        days.forEach { (day, details) ->
            val month = YearMonth.from(day)
            months[month] = (months[month] ?: Totals()) + details.totals
            total += details.totals
        }
        return Report(from, through, total, days.toMap(), months, categories.toMap(), sources.toMap(), budget,
            interestReceived, categoryReceipts.toMap())
    }
}

fun Iterable<Posted>.report(from: LocalDate, through: LocalDate): Report =
    ReportBuilder(from, through).apply { forEach(::add) }.build()
