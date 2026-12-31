package com.ggervzsss.gasta.ledger

internal fun Posting.debt(id: String, person: String, cents: Long, direction: Direction, terms: LoanTerms? = null) {
    require(id !in position.debts && person.isNotBlank() && cents > 0)
    val loan = Debt(entry.id, person, cents, direction, terms = terms)
    position = position.copy(debts = position.debts + (id to loan))
}

private fun Posting.reduce(id: String, cents: Long): Debt {
    val original = requireNotNull(position.debts[id]) { "Review the linked debt first." }
    require(cents in 1..original.due) { "Only ${money(original.due)} is outstanding." }
    position = position.copy(debts = position.debts + (id to original.copy(
        due = original.due - cents, chargesPaid = original.chargesPaid + original.chargesFor(cents),
    )))
    return original
}

internal fun Posting.lend(a: Loan): Effect {
    val terms = a.terms
    terms?.validate(a)
    debt(entry.id, a.person, a.cents, a.direction, terms)
    if (terms?.type == LoanType.Purchase && terms.down > 0) {
        change(requireNotNull(a.account), -terms.down)
        return Effect(spending = terms.down, financed = mapOf(terms.category.orEmpty() to terms.down))
    }
    a.account?.let { change(it, if (a.direction == Direction.IOwe) a.baseAmount else -a.baseAmount) }
    return Effect()
}

internal fun Posting.repay(a: Repay): Effect {
    require(a.interest >= 0)
    val loan = requireNotNull(position.debts[a.loan]) { "Review the linked loan first." }
    val incoming = loan.direction == Direction.OwedToMe
    val split = position.allocation(a.portions())
    if (a.components.isEmpty()) reduce(a.loan, a.principal)
    else {
        val bundle = position.loanComponents(a.loan)
        require(loan.bundle != null && a.components.keys.all { it in bundle })
        require(a.principal > 0 && a.components.values.total() == a.principal)
        for ((id, amount) in a.components) reduce(id, amount)
    }
    if (a.offsets.isNotEmpty()) {
        require(!incoming && a.account == null && a.link == null && a.interest == 0L)
        require(a.offsets.values.total() == a.principal)
        for ((id, amount) in a.offsets) {
            val other = reduce(id, amount)
            require(other.canOffset(loan)) { "Select opposite balances for the same person." }
        }
    }
    val full = Math.addExact(a.principal, a.interest)
    val amount = if (incoming) full else -full
    if (a.link != null) {
        require(a.account == null)
        links.requirePayment(a.link, amount)
    } else a.account?.let { change(it, amount) }
    return if (incoming) Effect(principalReceived = a.principal, income = a.interest)
           else Effect(principalPaid = split.principal, principalReceived = a.offsets.values.total(),
               spending = Math.addExact(split.spending, a.interest),
               financed = split.purchases, financingFees = split.fees)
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
    a.held?.let { share ->
        val original = requireNotNull(purchase.held)
        require(share.account == a.destination && original.copy(cents = share.cents) == share)
        val refunded = prior.mapNotNull { it.held?.cents }.total()
        require(a.cents == share.cents && a.cents in 1..(original.cents - refunded) && a.mine == 0L && a.others.isEmpty()) {
            "Refund only the remaining held share."
        }
        change(a.destination, a.cents)
        adjustFund(share.fund, a.destination, a.cents) { it.copy(used = Math.subtractExact(it.used, a.cents)) }
        return Effect(personalChanges = emptyMap())
    }
    val plan = position.refundPlan(a.receipt, purchase, prior)
    require(a.others.values.all { it > 0 } && plan.assign(a.cents, a.others) == a.mine) {
        "Assign the full refund."
    }
    a.others.forEach { (shareId, amount) ->
        val share = plan.shares.first { it.participant.id == shareId }
        val owedBack = share.owedBack(amount)
        if (amount > owedBack) reduce(shareId, amount - owedBack)
        if (owedBack > 0) debt("${entry.id}/$shareId", share.participant.person, owedBack, Direction.IOwe)
    }
    change(a.destination, a.cents)
    return Effect(refund = a.mine)
}

// An offset has a single receipt. Removing it restores both sides on replay.
fun Debt.canOffset(other: Debt) = direction != other.direction &&
    person.trim().equals(other.person.trim(), ignoreCase = true)

fun offsetPayment(targets: Map<String, Long>, credits: Map<String, Long>): Repay {
    require(targets.isNotEmpty() && credits.isNotEmpty())
    val amount = targets.values.total()
    require(amount > 0 && credits.values.total() == amount)
    return Repay(targets.keys.first(), amount, components = targets.takeIf { it.size > 1 }.orEmpty(),
        offsets = credits)
}
