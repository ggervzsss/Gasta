package com.ggervzsss.gasta.ledger

import java.time.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Portion(val person: String, val source: String, val cents: Long)

@Serializable @SerialName("sheet")
data class OpenSheet(
    val title: String, val portions: List<Portion>, val date: String? = null,
    val category: String? = null, val archived: Boolean = false,
) : Action {
    val cents get() = portions.map { it.cents }.total()
}

@Serializable
data class Member(val name: String, val owner: Boolean = false, val id: String = newId())

@Serializable @SerialName("group")
data class Group(val title: String, val members: List<Member>, val archived: Boolean = false) : Action

@Serializable @SerialName("groupBuy")
data class GroupBuy(val group: String, val payer: String, val cents: Long) : Action

/** With neither account nor link, settlement is confined to the group. */
@Serializable @SerialName("settlement")
data class Settlement(
    val group: String, val from: String, val to: String, val cents: Long,
    val account: String? = null, val link: String? = null,
) : Action

data class Suggestion(val from: String, val to: String, val cents: Long)

@Serializable
data class GroupBook(
    val definition: Group,
    val purchases: Map<String, GroupBuy> = emptyMap(),
    val settlements: Map<String, Settlement> = emptyMap(),
) {
    val members get() = definition.members
    val total get() = purchases.values.map { it.cents }.total()
    fun share() = members.map { it.id }.zip(splitEqually(total, members.size)).toMap()
    fun balances(): Map<String, Long> {
        val net = share().mapValues { -it.value }.toMutableMap()
        fun adjust(id: String, amount: Long) { net[id] = Math.addExact(net.getValue(id), amount) }
        purchases.values.forEach { adjust(it.payer, it.cents) }
        settlements.values.forEach { adjust(it.from, it.cents); adjust(it.to, -it.cents) }
        require(net.values.total() == 0L)
        return net
    }
    fun suggestions(): List<Suggestion> = buildList {
        val net = balances().toMutableMap()
        val paying = net.keys.filter { net.getValue(it) < 0 }.sortedBy { net[it] }
        val receiving = net.keys.filter { net.getValue(it) > 0 }.sortedByDescending { net[it] }.iterator()
        var to = receiving.asSequence().firstOrNull()
        for (from in paying) {
            while (net.getValue(from) < 0) {
                val creditor = requireNotNull(to)
                val payment = minOf(net.getValue(creditor), -net.getValue(from))
                add(Suggestion(from, creditor, payment))
                net[from] = net.getValue(from) + payment
                net[creditor] = net.getValue(creditor) - payment
                if (net.getValue(creditor) == 0L) to = if (receiving.hasNext()) receiving.next() else null
            }
        }
    }
}

internal fun Posting.shared(action: Action): Effect {
    fun put(id: String, group: GroupBook) {
        group.balances()
        position = position.copy(groups = position.groups + (id to group))
    }
    when (action) {
        is OpenSheet -> {
            require(action.title.isNotBlank() && action.portions.isNotEmpty() && action.cents > 0)
            action.date?.let { require(runCatching { LocalDate.parse(it) }.isSuccess) { "Enter a valid date." } }
            require(action.portions.all { it.person.isNotBlank() && it.cents > 0 && it.source.isNotBlank() })
            position = position.copy(sheets = position.sheets + (entry.id to action))
        }
        is Group -> {
            require(action.title.isNotBlank() && action.members.size >= 2) { "Enter at least two members." }
            require(action.members.all { it.id.isNotBlank() && it.name.isNotBlank() })
            require(action.members.distinctBy { it.id }.size == action.members.size)
            require(action.members.distinctBy { it.name.trim().lowercase() }.size == action.members.size) { "Use distinct member names." }
            require(action.members.count { it.owner } <= 1)
            put(entry.id, GroupBook(action))
        }
        is GroupBuy -> {
            val group = requireNotNull(position.groups[action.group]) { "This group is missing." }
            require(action.cents > 0 && group.members.any { it.id == action.payer })
            put(action.group, group.copy(purchases = group.purchases + (entry.id to action)))
        }
        is Settlement -> {
            val group = requireNotNull(position.groups[action.group]) { "This group is missing." }
            val net = group.balances()
            val owner = group.members.singleOrNull { it.owner }?.id
            val amount = action.cents
            require(amount > 0 && action.from != action.to &&
                (net[action.from] ?: 0L) <= -amount && (net[action.to] ?: 0L) >= amount) { "Review outstanding group balances." }
            if (action.account != null || action.link != null) {
                require(owner == action.to || owner == action.from) { "Only your own settlement can affect personal balances." }
                val signed = if (owner == action.to) amount else -amount
                if (action.link != null) {
                    require(action.account == null)
                    val original = links.find(action.link)
                    require((original?.entry?.action as? External)?.kind in listOf(FlowKind.Deposit, FlowKind.Withdrawal, FlowKind.OutsideTransfer, FlowKind.Decrease)
                        && original?.effect?.changes?.values?.singleOrNull() == signed && links.dependents(action.link).isEmpty()) {
                        "Choose an unlinked movement of the same amount and direction."
                    }
                } else change(requireNotNull(action.account), signed)
            }
            put(action.group, group.copy(settlements = group.settlements + (entry.id to action)))
        }
        else -> error("Unsupported operation")
    }
    return Effect()
}
