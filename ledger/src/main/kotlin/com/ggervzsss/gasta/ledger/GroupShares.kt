package com.ggervzsss.gasta.ledger

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class GroupIcon { Trip, Home, Food, Celebration, People }

/** A merchant return reduces the original shares. The member receiving
 * the money loses that much credit. A personal refund is only a reference. */
@Serializable @SerialName("groupRefund")
data class GroupRefund(
    val group: String, val receipt: String, val receiver: String, val cents: Long,
    val shares: Map<String, Long>, val link: String? = null,
) : Action

fun Group.split(cents: Long, participants: Collection<String>): Map<String, Long> {
    val ids = members.map { it.id }.filter { it in participants }
    require(ids.isNotEmpty() && ids.size == participants.size) { "Select at least one group member." }
    require(cents >= ids.size) { "Allow at least ₱0.01 per person." }
    return ids.zip(splitEqually(cents, ids.size)).toMap()
}

internal fun Group.validate(item: GroupBuy) {
    require(item.cents > 0 && members.any { it.id == item.payer }) { "Choose a payer and enter an amount." }
    if (item.parts.isEmpty()) {
        require(!item.exact)
        return
    }
    require(item.parts.values.all { it > 0 } && item.parts.values.total() == item.cents) {
        "The portions must add up to the full expense."
    }
    val equal = split(item.cents, item.parts.keys)
    require(item.exact || equal == item.parts) { "Review the equal shares." }
}

internal val GroupBook.originalMembers: List<String>
    get() = definition.originalMembers.ifEmpty { members.map { it.id } }

/** Legacy purchases split the accumulated total. Give each historical
 * receipt the difference between adjacent cumulative centavo allocations. */
fun GroupBook.partsFor(receipt: String): Map<String, Long> {
    val item = purchases.getValue(receipt)
    if (item.parts.isNotEmpty()) return item.parts
    val before = purchases.entries.takeWhile { it.key != receipt }.filter { it.value.parts.isEmpty() }
        .map { it.value.cents }.total()
    val ids = originalMembers
    val old = splitEqually(before, ids.size)
    val next = splitEqually(Math.addExact(before, item.cents), ids.size)
    return ids.mapIndexed { i, id -> id to next[i] - old[i] }.toMap()
}

fun GroupBook.refundable(receipt: String): Map<String, Long> {
    val shares = partsFor(receipt).toMutableMap()
    for (refund in refunds.values) if (refund.receipt == receipt) {
        refund.shares.forEach { (member, amount) -> shares[member] = shares.getValue(member) - amount }
    }
    return shares
}

fun GroupBook.returnMoney(receipt: String, receiver: String, amount: Long, link: String? = null): GroupRefund {
    val item = requireNotNull(purchases[receipt]) { "Review the original group expense." }
    val left = refundable(receipt)
    require(amount in 1..left.values.total()) { "Refund up to ${money(left.values.total())}." }
    val shares = left.keys.zip(proportional(amount, left.values.toList())).toMap().filterValues { it > 0 }
    return GroupRefund(item.group, receipt, receiver, amount, shares, link)
}

internal fun Posting.refundGroup(book: GroupBook, refund: GroupRefund): GroupBook {
    require(book.members.any { it.id == refund.receiver }) { "Choose who received the refund." }
    val revised = book.returnMoney(refund.receipt, refund.receiver, refund.cents, refund.link)
    require(revised == refund) { "Review how this change affects a later group refund." }
    if (refund.link != null) {
        require(book.members.single { it.id == refund.receiver }.owner) { "Only your own refund can link to your ledger." }
        val personal = links.find(refund.link)?.entry?.action as? Refund
        require(personal?.cents == refund.cents && links.dependents(refund.link).none { it.entry.action is GroupRefund }) {
            "Choose an unused personal refund of the same amount."
        }
    }
    return book.copy(refunds = book.refunds + (entry.id to refund))
}
