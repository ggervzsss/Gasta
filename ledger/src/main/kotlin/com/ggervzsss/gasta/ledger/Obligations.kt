package com.ggervzsss.gasta.ledger

internal fun Posting.debt(id: String, person: String, cents: Long, direction: Direction) {
    require(id !in position.debts && person.isNotBlank() && cents > 0)
    val loan = Debt(entry.id, person, cents, direction)
    position = position.copy(debts = position.debts + (id to loan))
}

private fun Posting.reduce(id: String, cents: Long): Debt {
    val original = requireNotNull(position.debts[id]) { "Review the linked debt first." }
    require(cents in 1..original.due) { "Only ${money(original.due)} is outstanding." }
    position = position.copy(debts = position.debts + (id to original.copy(due = original.due - cents)))
    return original
}

internal fun Posting.lend(a: Loan): Effect {
    debt(entry.id, a.person, a.cents, a.direction)
    a.account?.let { change(it, if (a.direction == Direction.IOwe) a.cents else -a.cents) }
    return Effect()
}

internal fun Posting.repay(a: Repay): Effect {
    require(a.interest >= 0)
    val loan = requireNotNull(position.debts[a.loan]) { "Review the linked loan first." }
    val incoming = loan.direction == Direction.OwedToMe
    if (a.components.isEmpty()) reduce(a.loan, a.principal)
    else {
        val bundle = position.loanComponents(a.loan)
        require(loan.bundle != null && a.components.keys.all { it in bundle })
        require(a.principal > 0 && a.components.values.total() == a.principal)
        for ((id, amount) in a.components) reduce(id, amount)
    }
    val full = Math.addExact(a.principal, a.interest)
    val amount = if (incoming) full else -full
    if (a.link != null) {
        require(a.account == null)
        val original = links.find(a.link)
        require((original?.entry?.action as? External)?.kind in setOf(FlowKind.Deposit, FlowKind.Withdrawal, FlowKind.OutsideTransfer, FlowKind.Decrease) && original?.effect?.changes?.values?.singleOrNull() == amount) {
            "Choose an earlier matching payment in the correct direction."
        }
        require(links.dependents(a.link).isEmpty()) { "This movement is already linked." }
    } else a.account?.let { change(it, amount) }
    return if (incoming) Effect(principalReceived = a.principal, income = a.interest)
           else Effect(principalPaid = a.principal, spending = a.interest)
}

internal fun Posting.forgive(a: CloseDebt): Effect {
    val loan = reduce(a.loan, a.cents)
    require(loan.direction == Direction.OwedToMe && loan.due == a.cents) { "Review the outstanding share." }
    return if (a.gift) Effect(spending = a.cents) else Effect(loss = a.cents)
}

internal fun Posting.refund(a: Refund): Effect {
    val purchase = requireNotNull(links.find(a.receipt)?.entry?.action as? Purchase) {
        "A refund requires the original purchase."
    }
    val prior = links.dependents(a.receipt).mapNotNull { it.entry.action as? Refund }
    require(a.cents > 0 && a.mine >= 0 && a.others.values.all { it > 0 })
    require(Math.addExact(a.mine, a.others.values.total()) == a.cents) { "Assign the full refund." }
    require(a.mine <= purchase.personal - prior.map { it.mine }.total()) { "Refund exceeds your remaining share." }
    a.others.forEach { (shareId, amount) ->
        val share = requireNotNull((purchase.advanced + purchase.contributions).find { it.id == shareId }) {
            "Choose an original participant."
        }
        require(amount <= share.cents - prior.mapNotNull { it.others[shareId] }.total()) {
            "Refund exceeds this person's remaining share."
        }
        val due = if (share in purchase.advanced) position.debts.getValue(shareId).due else 0L
        val applied = minOf(amount, due)
        if (applied > 0) reduce(shareId, applied)
        if (applied < amount) debt("${entry.id}/$shareId", share.person, amount - applied, Direction.IOwe)
    }
    change(a.destination, a.cents)
    return Effect(refund = a.mine)
}
