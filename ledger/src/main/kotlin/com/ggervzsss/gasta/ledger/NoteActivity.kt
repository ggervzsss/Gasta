package com.ggervzsss.gasta.ledger

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A journal edge, never a second posting. A missing receipt means note-only. */
@Serializable @SerialName("noteItem")
data class NoteItem(
    val sheet: String,
    val cents: Long,
    val contributor: String? = null,
    val category: String? = null,
    val receipt: String? = null,
    val used: Long = 0,
    val occurredAt: Long,
) : Action {
    val incoming get() = contributor != null
}

val Purchase.plainPayment get() = billCycle == null && reserve == null && borrowed.isEmpty() &&
    advanced.isEmpty() && contributions.isEmpty() && treatsReceived.isEmpty() && treated.isEmpty()

fun Action.linkable(incoming: Boolean) = when (this) {
    is Purchase -> !incoming && groupShare == null && plainPayment && noteCredit == 0L
    is External -> incoming && kind == FlowKind.Deposit
    else -> false
}

data class NoteTotals(val spent: Long, val received: Long, val tracked: Long, val used: Long) {
    val available get() = tracked - used
}

fun Iterable<NoteItem>.noteTotals(): NoteTotals {
    var spent = 0L
    var received = 0L
    var tracked = 0L
    var used = 0L
    for (item in this) {
        if (item.incoming) {
            received = Math.addExact(received, item.cents)
            if (item.receipt != null) tracked = Math.addExact(tracked, item.cents)
        } else {
            spent = Math.addExact(spent, item.cents)
            used = Math.addExact(used, item.used)
        }
    }
    return NoteTotals(spent, received, tracked, used)
}

/** A backdated purchase must leave enough for every subsequent funded purchase,
 * including those made before the next deposit. Group equal timestamps together. */
fun List<NoteItem>.availableAt(at: Long): Long {
    var balance = noteTotals().available
    var available = balance
    if (at == Long.MAX_VALUE) return balance
    val later = filter { it.occurredAt > at && (it.used > 0 || it.incoming && it.receipt != null) }
        .groupBy { it.occurredAt }
    for (time in later.keys.sortedDescending()) {
        balance = Math.subtractExact(balance, later.getValue(time).noteTotals().available)
        available = minOf(available, balance)
    }
    return available
}

internal fun Posting.postNoteItem(item: NoteItem): Effect {
    require(item.sheet in position.sheets) { "This money note is missing." }
    require(item.cents > 0 && item.occurredAt <= entry.at && item.used in 0..item.cents)
    if (item.incoming) require(!item.contributor.isNullOrBlank() && item.used == 0L)
    if (item.receipt == null) require(item.used == 0L)
    else {
        val original = requireNotNull(links.find(item.receipt)?.entry) { "Unlink the note before changing this transaction." }
        require(original.at == item.occurredAt && links.dependents(original.id).isEmpty()) {
            "Choose an unused transaction with the same date."
        }
        val valid = when (val a = original.action) {
            is Purchase -> !item.incoming && a.groupShare == null && a.plainPayment && a.noteCredit == item.used && a.cents == item.cents
            is External -> item.incoming && a.cents == item.cents &&
                (a.kind == FlowKind.Deposit || a.kind == FlowKind.Increase && a.contributor != null) &&
                (a.contributor == null || item.contributor == a.contributor)
            else -> false
        }
        require(valid) { "Review the linked note amount and transaction type first." }
    }
    if (item.used > 0) {
        val prior = links.dependents(item.sheet).mapNotNull { it.entry.action as? NoteItem }
        require(prior.availableAt(item.occurredAt) >= item.used) {
            "Use only contributions received by this purchase date."
        }
    }
    return Effect()
}

fun Dashboard.noteCommand(
    item: Entry, transaction: Entry? = null, link: Boolean = false,
): Command {
    val a = item.action as NoteItem
    require(a.receipt == transaction?.id)
    return command(add = listOfNotNull(transaction?.takeUnless { link }, item))
}
