package com.ggervzsss.gasta.ledger

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One owner and purpose can span several accounts. Keep zero locations for history. */
@Serializable
data class HeldFund(
    val owner: String,
    val purpose: String,
    val balances: Map<String, Long>,
    val received: Long = 0,
    val used: Long = 0,
    val returned: Long = 0,
    val kept: Long = 0,
    val completed: Boolean = false,
) {
    val title get() = purpose.ifBlank { owner }
    val remaining get() = balances.values.total()
    fun at(account: String) = balances[account] ?: 0L
}

@Serializable
data class HeldShare(val fund: String, val account: String, val cents: Long)

enum class FundKind(val label: String) {
    Deposit("Held deposit"), Mark("Marked as held"), Return("Returned funds"),
    Keep("Made mine"), Transfer("Held transfer"), Complete("Completed fund"), Reopen("Reopened fund"),
}

@Serializable @SerialName("fund")
data class FundEntry(
    val account: String, val kind: FundKind, val cents: Long,
    val fund: String? = null, val owner: String = "", val purpose: String = "",
    val destination: String? = null,
) : Action

fun Position.held(account: String) = funds.values.fold(0L) { sum, f -> Math.addExact(sum, f.at(account)) }
fun Position.spendable(id: String) = if (id == CASH) available else balance(id) - held(id)
val Position.personalHoldings get() = holdings - funds.values.map { it.remaining }.total()

fun Entry.fundId(): String? = when (val a = action) {
    is FundEntry -> a.fund ?: id
    is InterestCredit -> a.held?.fund
    is Purchase -> a.held?.fund
    is Refund -> a.held?.fund
    else -> null
}

internal fun Posting.adjustFund(id: String, account: String, amount: Long, update: (HeldFund) -> HeldFund) {
    val original = requireNotNull(position.funds[id]) { "Choose an existing fund." }
    require(!original.completed) { "Reopen this fund first." }
    require(position.accounts[account]?.archived == false) { "Choose an active account." }
    val after = Math.addExact(original.at(account), amount)
    require(after >= 0) { "Only ${money(original.at(account))} is held here for ${original.owner}." }
    val next = update(original.copy(balances = original.balances + (account to after)))
    position = position.copy(funds = position.funds + (id to next))
}

internal fun Posting.postFund(a: FundEntry): Effect {
    val id = a.fund ?: entry.id
    val account = a.account
    val n = a.cents
    require(position.accounts[account]?.archived == false) { "Choose an active account." }
    if (a.fund == null) {
        require(a.kind == FundKind.Deposit || a.kind == FundKind.Mark)
        require(a.owner.isNotBlank() && id !in position.funds) { "Enter who the money belongs to." }
        val new = HeldFund(a.owner.trim(), a.purpose.trim(), emptyMap())
        position = position.copy(funds = position.funds + (id to new))
    } else require(a.owner.isEmpty() && a.purpose.isEmpty())
    val f = position.funds.getValue(id)
    require((a.kind == FundKind.Transfer) == (a.destination != null))
    if (a.kind == FundKind.Complete || a.kind == FundKind.Reopen) {
        require(n == 0L && account in f.balances && f.remaining == 0L && f.completed == (a.kind == FundKind.Reopen)) {
            "Use, return or keep the remaining funds first."
        }
        position = position.copy(funds = position.funds + (id to f.copy(completed = !f.completed)))
        return Effect(personalChanges = emptyMap())
    }
    require(n > 0)
    when (a.kind) {
        FundKind.Deposit, FundKind.Mark -> {
            if (a.kind == FundKind.Deposit) change(account, n)
            else {
                require(n <= position.spendable(account)) { "Only mark money you already own." }
                unchanged(account)
            }
            adjustFund(id, account, n) { it.copy(received = Math.addExact(it.received, n)) }
        }
        FundKind.Return -> {
            adjustFund(id, account, -n) { it.copy(returned = Math.addExact(it.returned, n)) }
            change(account, -n)
        }
        FundKind.Transfer -> {
            val to = requireNotNull(a.destination)
            require(to != account && to in position.accounts) { "Choose another account." }
            adjustFund(id, account, -n) { it }
            change(account, -n)
            change(to, n)
            adjustFund(id, to, n) { it }
        }
        FundKind.Keep -> {
            adjustFund(id, account, -n) { it.copy(kept = Math.addExact(it.kept, n)) }
            unchanged(account)
            return Effect(income = n, personalChanges = mapOf(account to n))
        }
    }
    return Effect(personalChanges = emptyMap())
}

/** Combine the physical debit once, even when the same bank supplies both portions. */
internal fun Posting.payHeld(a: Purchase, share: HeldShare): Long {
    require(share.cents > 0 && a.groupShare == null && a.noteCredit == 0L)
    require(a.sources.values.all { it > 0 })
    adjustFund(share.fund, share.account, -share.cents) { it.copy(used = Math.addExact(it.used, share.cents)) }
    val debit = Math.addExact(a.sources[share.account] ?: 0L, share.cents)
    change(share.account, -debit)
    for ((id, amount) in a.sources) if (id != share.account) change(id, -amount)
    return a.sources.values.total()
}
