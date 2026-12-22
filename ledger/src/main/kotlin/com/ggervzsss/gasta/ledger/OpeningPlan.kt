package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.ZoneId

/** A starting balance can include fresh money, one account withdrawal, and
 * unassigned cash from earlier days. A withdrawal is never new income. */
data class OpeningPlan(
    val source: String?,
    val amount: Long,
    val saveTo: String?,
    val savings: Long,
    val carried: Long,
    val available: Long,
    val accountsAfter: Map<String, Long>,
) {
    fun command(home: Dashboard, now: Instant, zone: ZoneId): Command {
        require(!home.active && budgetDay(now).toString() == home.today &&
            home.openingPlan(source, amount, saveTo, savings) == this) {
            "The budget day or balances changed. Review the new amounts."
        }
        return home.setup(now, zone, if (source == null) amount else 0L,
            if (source == null || amount == 0L) emptyMap() else mapOf(source to amount), saveTo, savings)
    }
}

fun Dashboard.openingPlan(source: String?, amount: Long, saveTo: String?, savings: Long): OpeningPlan {
    require(!active) { "A budget already exists for today." }
    val balances = position
    val pending = balances.pending.values.total()
    require(savings in 0..pending) { "Review the amount to save." }
    require(amount >= 0) { "Review today’s amount." }
    val destination = saveTo.takeIf { savings > 0 }
    require(savings == 0L || destination != null) { "Choose where to save the leftover." }
    val after = linkedMapOf<String, Long>()
    fun balance(id: String): Long {
        val account = balances.accounts[id]
        require(account != null && !account.archived) { "Choose an active account." }
        return account.balance
    }
    // Claim to an account precedes Start in the atomic command. Include that
    // deposit exactly once even when the same account also funds today.
    if (destination != null) after[destination] = Math.addExact(balance(destination), savings)
    if (source != null) {
        val before = after[source] ?: balance(source)
        require(before >= amount) { "Short by ${money(amount - before)} in ${balances.label(source)}." }
        after[source] = before - amount
    } else {
        Math.addExact(balances.holdings, amount)
    }
    val carry = pending - savings
    return OpeningPlan(source, amount, destination, savings, carry, Math.addExact(carry, amount), after)
}
