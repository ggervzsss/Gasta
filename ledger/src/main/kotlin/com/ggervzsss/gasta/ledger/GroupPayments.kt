package com.ggervzsss.gasta.ledger

val GroupBuy.paidBy get() = payments.ifEmpty { mapOf(payer to cents) }

internal fun Posting.validateReceipt(book: GroupBook, buy: GroupBuy) {
    val payments = buy.paidBy
    require(buy.payer in payments && payments.keys.all { id -> book.members.any { it.id == id } } &&
        payments.values.all { it > 0 } && payments.values.total() == buy.cents) {
        "Payments must add up to the full expense."
    }
    require(!buy.linked || buy.receipt != null)
    val id = buy.receipt ?: return
    val owner = requireNotNull(book.members.singleOrNull { it.owner }) { "Include yourself first." }
    val paid = payments[owner.id] ?: 0L
    val share = buy.parts[owner.id] ?: 0L
    require(buy.parts.isNotEmpty() && (paid > 0 || share > 0)) { "Only track your own payment or share." }
    val row = requireNotNull(links.find(id)) { "Review the group expense before removing its receipt." }
    val purchase = row.entry.action as? Purchase
    require(purchase?.groupShare == share && row.effect.outflow == paid && links.dependents(id).isEmpty()) {
        "The receipt must match your payment and your share and cannot already be linked."
    }
    require(!buy.linked || paid > 0)
}

fun GroupBuy.myPayment(book: GroupBook): Long = paidBy[book.members.find { it.owner }?.id] ?: 0
fun GroupBuy.myShare(book: GroupBook): Long = parts[book.members.find { it.owner }?.id] ?: 0

/** Sharing changes the personal cost of an existing receipt but never debits its sources twice. */
fun Dashboard.recordGroupExpense(
    groupEntry: Entry, transaction: Entry? = null, existing: Boolean = false, editing: Boolean = false,
): Command {
    val buy = groupEntry.action as GroupBuy
    val book = position.groups.getValue(buy.group)
    val original = book.purchases[groupEntry.id]
    require((original != null) == editing)
    require(original == null || original.receipt == transaction?.id && original.linked == existing) {
        "Unlink the original payment first."
    }
    val receipt = transaction?.let {
        val purchase = it.action as Purchase
        require(!existing || editing || purchase.linkable(false)) { "Choose an unused personal expense." }
        require(purchase.sources.values.total() == buy.myPayment(book)) { "Match the amount you paid." }
        it.copy(action = purchase.copy(groupShare = buy.myShare(book)))
    }
    val group = groupEntry.copy(action = buy.copy(receipt = receipt?.id, linked = existing))
    return when {
        editing -> command(replace = listOfNotNull(receipt, group), reason = "Edit shared expense")
        existing -> command(replace = listOf(requireNotNull(receipt)), add = listOf(group), reason = "Link group expense")
        else -> command(add = listOfNotNull(receipt, group))
    }
}

fun Dashboard.removeGroupExpense(group: Entry, receipt: Entry?, keepPayment: Boolean): Command {
    val buy = group.action as GroupBuy
    require(buy.receipt == receipt?.id)
    if (receipt == null) return command(remove = listOf(group.id), reason = "Remove group expense")
    if (!keepPayment) {
        require(!buy.linked) { "Keep the original transaction when unlinking." }
        return command(remove = listOf(group.id, receipt.id), reason = "Reverse group expense and payment")
    }
    val purchase = receipt.action as Purchase
    require(purchase.sources.isNotEmpty()) { "There is no payment to keep." }
    return command(remove = listOf(group.id), replace = listOf(receipt.copy(action = purchase.copy(groupShare = null))),
        reason = "Keep full personal payment and remove group expense")
}
