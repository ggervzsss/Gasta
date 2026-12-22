package com.ggervzsss.gasta.app.receipts

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.design.BalanceField
import com.ggervzsss.gasta.app.design.MoneyTotal
import com.ggervzsss.gasta.app.design.OptionStrip
import com.ggervzsss.gasta.ledger.*

private enum class Allocation(val label: String) { Mine("My share"), Other("One person"), Split("Split refund") }

private fun List<PersonAmount>.label(index: Int): String {
    val name = get(index).person
    return if (count { it.person == name } > 1) "$name · share ${index + 1}" else name
}

internal fun Purchase.refundLabels(entry: Entry): Map<String, String> {
    val shares = advanced + contributions
    return buildMap {
        shares.forEachIndexed { index, share ->
            val name = shares.label(index)
            put(share.id, "$name owes you")
            put("${entry.id}/${share.id}", "You owe $name")
        }
    }
}

@Composable
internal fun RefundFields(
    plan: RefundPlan, position: Position, busy: Boolean, review: (Refund) -> Unit,
) {
    var amount by rememberSaveable { mutableStateOf("") }
    var destination by rememberSaveable { mutableStateOf<String?>(null) }
    var allocation by rememberSaveable { mutableStateOf(Allocation.Mine) }
    var recipient by rememberSaveable { mutableStateOf<String?>(null) }
    val amounts = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String, String>() }
    val cents = amount.cents()
    val shares = plan.shares
    val participants = remember(shares) { shares.map { it.participant } }
    val split = allocation == Allocation.Split
    Line("Remaining refundable", money(plan.remaining))
    if (plan.remaining == 0L) {
        Text("This purchase has been fully refunded.")
        return
    }
    Input("Received (₱)", amount, { amount = it }, true)
    if (shares.isNotEmpty()) {
        Text("Who is this refund for?", style = MaterialTheme.typography.titleSmall)
        OptionStrip(Allocation.entries.map { it.label }, allocation.ordinal) {
            allocation = Allocation.entries[it]
        }
        if (split) {
            Text("Enter each person’s portion. The rest is yours.")
            TextButton({
                plan.split(requireNotNull(cents)).forEach { (id, part) -> amounts[id] = part.decimal() }
            }, enabled = cents != null && cents in 1..plan.remaining) { Text("Split proportionally") }
        }
        if (allocation != Allocation.Mine) shares.forEachIndexed { index, share ->
            val id = share.participant.id
            val label = participants.label(index)
            val limit = money(share.remaining) + " left"
            if (split) Input("$label · $limit", amounts[id].orEmpty(), { amounts[id] = it }, true)
            else Choice(label, limit, selected = recipient == id) { recipient = id }
        }
    }
    val others = when (allocation) {
        Allocation.Mine -> emptyMap()
        Allocation.Other -> recipient?.let { mapOf(it to (cents ?: 0L)) }.orEmpty()
        Allocation.Split -> amounts.filterValues { it.isNotBlank() }.mapValues { it.value.cents() ?: -1L }
    }
    val chosen = allocation != Allocation.Other || recipient != null
    val result = if (cents != null && chosen) runCatching { plan.assign(cents, others) } else null
    val mine = result?.getOrNull()
    if (mine != null) {
        MoneyTotal("My refund", mine)
        for ((index, share) in shares.withIndex()) {
            val portion = others[share.participant.id] ?: continue
            val due = share.owedBack(portion)
            val label = participants.label(index)
            if (portion > due) Line("Reduce debt · $label", money(portion - due))
            if (due > 0) Line("You’ll owe $label", money(due))
        }
    } else if (amount.isNotBlank() && chosen) {
        Text(result?.exceptionOrNull()?.message ?: "Enter a valid amount.", color = MaterialTheme.colorScheme.error)
    }
    BalanceField("Received in", position, destination, { destination = it }, includeCash = true)
    Primary("Review refund", !busy && destination != null && mine != null) {
        review(plan.action(requireNotNull(destination), requireNotNull(cents), others))
    }
}
