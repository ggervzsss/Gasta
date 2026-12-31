package com.ggervzsss.gasta.app.entry

import com.ggervzsss.gasta.app.design.decimal
import com.ggervzsss.gasta.ledger.*

internal val Part.isSource get() = role.canCoverAll || role == Role.Contribution
internal val Plan.recipients get() = people.filterNot { it.isSource }
internal val Plan.funders get() = people.filter { it.isSource }
internal val Plan.paymentOnly get() = copy(people = funders)
internal fun Plan.withRecipients(parts: List<Part>) = copy(people = funders + parts)

internal fun Plan.sourceLabel(position: Position, purchase: Purchase?): String {
    held?.let {
        val fund = position.funds[it.fund]
        val name = fund?.title ?: "Unavailable fund"
        return (if (it.cents > 0 && (primary != null || portions.isNotEmpty() || funders.isNotEmpty())) "Split" else position.label(it.account)) +
            " · " + name + " · Held funds"
    }
    val count = (purchase?.sources?.size ?: (portions.size + if (primary == null) 0 else 1)) + funders.size
    return when {
        count > 1 -> "Split · $count sources"
        funders.size == 1 -> funders.first().role.label + " · " + funders.first().name
        primary == CASH -> "Daily budget"
        else -> (primary ?: portions.keys.singleOrNull())?.let(position::label) ?: "Choose a source"
    }
}

internal fun Plan.forSplit(total: Long, budgetActive: Boolean): Plan {
    val balances = primary?.takeUnless { total == 0L || it == CASH && !budgetActive }
    return copy(held = held?.let { if (it.cents == 0L) it.copy(cents = total) else it }, primary = balances, fullAmount = false, people = people.map {
        if (fullAmount && it.role.canCoverAll) it.copy(amount = total.decimal()) else it
    })
}

internal fun Plan.fixedTotal(): Long? = runCatching {
    Math.addExact((portions.values + funders.map { it.amount }).map { parsePesos(it) }.total(), held?.cents ?: 0L)
}.getOrNull()

internal fun Plan.removeSource(balance: String?, part: String?): Plan = copy(
    primary = primary?.takeUnless { it == balance },
    portions = if (balance == null) portions else portions - balance,
    people = people.filterNot { it.isSource && it.id == part },
)

internal fun Plan.setBalance(id: String, value: Long, remainder: Boolean): Plan {
    val base = removeSource(id, null)
    return if (remainder) base.copy(primary = id)
    else base.copy(portions = base.portions + (id to value.decimal()))
}

internal fun ManualDraft.withPayment(next: Plan): ManualDraft {
    val total = next.fixedTotal()
    return if (!next.fullAmount && next.primary == null && total != null && total > 0 &&
        (expression.isBlank() || runCatching { calculate(expression).cents }.getOrNull() == 0L))
        copy(plan = next, expression = total.decimal().removeSuffix(".00"))
    else copy(plan = next)
}
