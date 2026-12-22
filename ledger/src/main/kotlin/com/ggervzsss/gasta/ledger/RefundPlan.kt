package com.ggervzsss.gasta.ledger

data class RefundShare(val participant: PersonAmount, val remaining: Long, val due: Long) {
    fun owedBack(amount: Long): Long = (amount - due).coerceAtLeast(0L)
}

/** A refund belongs to the people who paid for the purchase. Its destination
 * is independent of this allocation. Always split against remaining shares. */
data class RefundPlan(val receipt: String, val mine: Long, val shares: List<RefundShare>) {
    val remaining = Math.addExact(mine, shares.map { it.remaining }.total())

    fun split(cents: Long): Map<String, Long> {
        require(cents in 1..remaining) { "Refund up to ${money(remaining)}." }
        val allocations = proportional(cents, listOf(mine) + shares.map { it.remaining })
        return shares.mapIndexed { index, share -> share.participant.id to allocations[index + 1] }.toMap()
    }

    fun assign(cents: Long, others: Map<String, Long>): Long {
        require(cents in 1..remaining) { "Refund up to ${money(remaining)}." }
        others.forEach { (id, amount) ->
            val share = requireNotNull(shares.find { it.participant.id == id }) { "Choose an original participant." }
            require(amount in 0..share.remaining) {
                "${share.participant.person} has ${money(share.remaining)} left to refund."
            }
        }
        val personal = Math.subtractExact(cents, others.values.total())
        require(personal >= 0) { "The shares exceed the amount received." }
        require(personal <= mine) { "Your remaining share is ${money(mine)}." }
        return personal
    }

    fun action(destination: String, cents: Long, others: Map<String, Long>): Refund =
        Refund(receipt, destination, cents, assign(cents, others), others.filterValues { it > 0 })
}

fun Position.refundPlan(receipt: String, purchase: Purchase, refunds: List<Refund>): RefundPlan {
    val related = refunds.filter { it.receipt == receipt }
    val remaining = purchase.personal - related.map { it.mine }.total()
    val others = (purchase.advanced + purchase.contributions).map { person ->
        val refunded = related.mapNotNull { it.others[person.id] }.total()
        val due = if (person in purchase.advanced) debts[person.id]?.due ?: 0L else 0L
        RefundShare(person, person.cents - refunded, due)
    }
    return RefundPlan(receipt, remaining, others)
}
