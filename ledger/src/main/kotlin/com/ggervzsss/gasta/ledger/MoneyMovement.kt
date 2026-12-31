package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.ZoneId

/** A transfer has one source or one destination. A null destination without
 * allocations means an outgoing transfer from one tracked account.
 * Calendar changes, reserves and dependency ordering are rechecked on replay. */
data class TransferRequest(
    val sources: Map<String, Long>,
    val destination: String?,
    val allocations: Map<String, Long>? = null,
) {
    fun validate(home: Dashboard): Long {
        val p = home.position
        require(sources.isNotEmpty()) { "Choose a source and enter an amount." }
        require(destination !in sources) { "Choose different balances." }
        if (allocations != null) {
            require(destination == null && sources.size == 1) { "Choose one source for multiple destinations." }
            require(allocations.isNotEmpty()) { "Enter a destination amount." }
            for ((id, value) in allocations) {
                require(id !in sources) { "Choose different balances." }
                require(value > 0) { "Enter a positive amount for each destination." }
                require(if (id == CASH) home.active else p.accounts[id]?.archived == false) {
                    "Choose an active destination."
                }
            }
            require(allocations.values.total() == sources.values.single()) { "Check the transfer total." }
        } else if (destination == null) {
            require(sources.size == 1 && CASH !in sources) { "Send from one account to a destination outside Gasta." }
        } else if (destination != CASH) {
            require(p.accounts[destination]?.archived == false) { "Choose an active destination account." }
        }
        for ((id, amount) in sources) {
            require(amount > 0) { "Enter a positive amount for each source." }
            if (id == CASH) require(home.active) { "Start a budget before transferring daily cash." }
            else require(p.accounts[id]?.archived == false) { "Choose an active source account." }
            val balance = p.spendable(id)
            require(amount <= balance) { "Short by ${money(amount - balance)} in ${p.label(id)}." }
        }
        return sources.values.total()
    }

    fun command(home: Dashboard, at: Instant, zone: ZoneId, note: String): Command {
        val total = validate(home)
        require(budgetDay(at).toString() == home.today) { "Choose a time within the current budget day." }
        if (allocations != null) {
            // Each receiving account gets a normal, independently editable
            // History entry. The entire set shares a retry key and transaction.
            val source = sources.keys.single()
            return home.command(add = allocations.map { (target, amount) ->
                Entry(Move(mapOf(source to amount), target), at.toEpochMilli(), zone.id, note = note.trim())
            })
        }
        if (destination == CASH && !home.active) {
            return home.setup(at, zone, 0, sources, note)
        }
        val action = if (destination == null) External(sources.keys.single(), total, FlowKind.OutsideTransfer)
            else Move(sources, destination)
        return home.command(add = listOf(Entry(action, at.toEpochMilli(), zone.id, note = note.trim())))
    }
}

fun Dashboard.adjustedAvailable(amount: Long, increase: Boolean): Long {
    require(active) { "Start a budget first." }
    require(amount > 0L) { "Enter a positive amount." }
    val available = position.available
    require(increase || available >= amount) { "Only ${money(available)} is available." }
    if (increase) Math.addExact(position.holdings, amount)
    return if (increase) Math.addExact(available, amount) else available - amount
}

val paymentKinds = setOf(FlowKind.Deposit, FlowKind.Withdrawal, FlowKind.OutsideTransfer, FlowKind.Decrease)

internal fun Links.requirePayment(id: String, amount: Long) {
    val original = find(id)
    require((original?.entry?.action as? External)?.contributor == null &&
        (original?.entry?.action as? External)?.kind in paymentKinds &&
        original?.effect?.changes?.values?.singleOrNull() == amount) {
        "Choose an earlier matching payment in the correct direction."
    }
    require(dependents(id).isEmpty()) { "This movement is already linked." }
}
