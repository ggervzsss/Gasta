package com.ggervzsss.gasta.ledger

import kotlinx.serialization.Serializable

enum class LoanType { Cash, Purchase, Record }

@Serializable
data class LoanTerms(
    val type: LoanType,
    val interest: Long = 0,
    val fees: Long = 0,
    val category: String? = null,
    val down: Long = 0,
) {
    val charges get() = Math.addExact(interest, fees)

    fun validate(loan: Loan) {
        require(interest >= 0 && fees >= 0 && down >= 0 && charges < loan.cents) {
            "Interest and fees must leave some principal."
        }
        require(category == null || category.isNotBlank())
        if (type == LoanType.Purchase) {
            require(loan.direction == Direction.IOwe && (down > 0) == (loan.account != null)) {
                "Choose a payment source only for the down payment."
            }
            Math.addExact(loan.cents, down)
        } else require(down == 0L && category == null)
        if (type == LoanType.Record) require(loan.account == null && charges == 0L)
        if (loan.direction == Direction.OwedToMe) require(charges == 0L)
    }
}

val Loan.kind get() = terms?.type ?: if (account == null) LoanType.Record else LoanType.Cash
val Loan.baseAmount get() = Math.addExact(cents - (terms?.charges ?: 0L), terms?.down ?: 0L)
val Debt.chargesLeft get() = (terms?.charges ?: 0L) - chargesPaid

// The original balance includes future charges. Round the cumulative share once,
// so splitting a payment into several receipts cannot create or erase centavos.
private fun share(amount: Long, total: Long, part: Long): Long = when {
    amount == 0L || part == 0L -> 0L
    amount == total -> part
    else -> proportional(part, listOf(amount, total - amount)).first()
}

fun Debt.chargesFor(amount: Long): Long {
    require(amount in 0..due)
    if (amount == due) return chargesLeft
    if (chargesLeft == 0L || amount == 0L) return 0
    val schedule = plan
    if (schedule == null) {
        val paid = principal - due
        val totalCost = requireNotNull(terms).charges
        // A removed custom schedule can leave a different ratio. Never
        // retroactively shift its charges onto an already settled date.
        if (chargesPaid != share(paid, principal, totalCost)) return share(amount, due, chargesLeft)
        return share(paid + amount, principal, totalCost) - chargesPaid
    }
    val costs = requireNotNull(schedule.charges)
    var left = amount
    var cost = 0L
    schedule.dates(due).forEachIndexed { i, row ->
        val settled = row.planned - row.remaining
        val part = minOf(left, row.remaining)
        cost += share(settled + part, row.planned, costs[i]) - share(settled, row.planned, costs[i])
        left -= part
        if (left == 0L) return cost
    }
    error("Payment exceeds the schedule.")
}

/** Split each column separately. Keep the small rounding correction on the last date. */
fun installmentColumn(total: Long, count: Int): List<Long> {
    require(count in 1..120 && total >= 0)
    return List(count) { total / count + if (it == count - 1) total % count else 0L }
}

fun Installments.withCharges(cost: Long): Installments {
    require(cost in 0..total)
    if (cost == 0L && charges == null) return this
    val costs = charges ?: if (amounts == null) installmentColumn(cost, count) else proportional(cost, amounts)
    val values = amounts ?: installmentColumn(total - cost, count).zip(costs) { a, b -> Math.addExact(a, b) }
    require(costs.size == count && values.size == count && costs.total() == cost &&
        costs.indices.all { costs[it] in 0..values[it] }) { "Review the principal and financing charges." }
    return copy(amounts = values, charges = costs)
}

data class LoanAllocation(
    val principal: Long,
    val charges: Long,
    val purchases: Map<String, Long>,
    val fees: Long,
) {
    val spending get() = Math.addExact(charges, purchases.values.total())
}

// Empty key means General. Catalog category IDs are always nonblank.
fun Position.allocation(parts: Map<String, Long>): LoanAllocation {
    val purchases = mutableMapOf<String, Long>()
    var charges = 0L
    var fees = 0L
    val total = parts.values.total()
    parts.forEach { (id, amount) ->
        val debt = requireNotNull(debts[id])
        require(amount in 1..debt.due) { "Review the remaining balance." }
        val cost = debt.chargesFor(amount)
        charges += cost
        val terms = debt.terms
        if (terms != null && terms.fees > 0) {
            fees += share(debt.chargesPaid + cost, terms.charges, terms.fees) -
                share(debt.chargesPaid, terms.charges, terms.fees)
        }
        if (debt.terms?.type == LoanType.Purchase && amount > cost) {
            val key = debt.terms.category.orEmpty()
            purchases[key] = (purchases[key] ?: 0L) + (amount - cost)
        }
    }
    return LoanAllocation(total - charges, charges, purchases, fees)
}
