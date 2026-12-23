package com.ggervzsss.gasta.app.receipts

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import com.ggervzsss.gasta.app.design.Choice
import com.ggervzsss.gasta.app.design.Line
import com.ggervzsss.gasta.app.design.displayDate
import com.ggervzsss.gasta.ledger.*

internal val Action.paymentLink: String?
    get() = when (this) {
        is Repay -> link
        is Settlement -> link
        else -> null
    }

@Composable
internal fun PaymentLink(
    entry: Entry, details: ReceiptDetails, home: Dashboard, busy: Boolean, inspect: (String) -> Unit,
    review: (Command) -> Unit,
) {
    val action = entry.action
    val source = details.source
    val p = home.position
    val detached = when (action) {
        is Repay -> {
            for ((id, applied) in action.portions()) {
                val loan = details.loans[id] ?: continue
                val debt = loan.debt
                Text(debt.person, style = MaterialTheme.typography.titleMedium)
                Choice("Loan receipt", loan.description.ifBlank { money(debt.principal) }) { inspect(debt.origin) }
                if (action.components.isNotEmpty()) Line("Applied here", money(applied))
                for (part in loan.schedule) {
                    val allocation = part.allocations.find { it.receipt == entry.id } ?: continue
                    Line("Due " + part.due.date.toString().displayDate(), money(allocation.amount))
                    Line("Left on installment", money(part.due.remaining))
                }
                Line("Loan balance now", money(debt.due))
            }
            Line("Principal", money(action.principal))
            if (action.interest != 0L) Line("Interest", money(action.interest))
            if (action.account == null && action.link == null) Text("Record only · no tracked money moved.")
            action.copy(link = null)
        }
        is Settlement -> {
            val group = p.groups.getValue(action.group)
            val names = group.members.associate { it.id to it.name }
            Text(group.definition.title)
            Line("${names[action.from]} → ${names[action.to]}", money(action.cents))
            if (action.account == null && action.link == null) Text("Record only · no tracked money moved.")
            action.copy(link = null)
        }
        else -> return
    }
    if (source != null) {
        Choice("Linked transaction", source.movementLabel(p)) { inspect(source.entry.id) }
        TextButton({
            review(home.command(replace = listOf(entry.copy(action = detached)), reason = "Unlink transaction"))
        }, enabled = !busy) { Text("Unlink transaction") }
    }
}

@Composable
internal fun PaymentReview(action: Action, home: Dashboard, outcome: Commit, removing: Boolean) {
    if (action !is Repay && action !is Settlement) return
    val before = home.position
    val after = outcome.cursor.position
    val account = if (action is Repay) action.account else (action as Settlement).account
    val explanation = when {
        !removing -> "The payment stays recorded. The original transaction stays in its account and becomes available to link again."
        action.paymentLink != null -> "Undo the payment only. The original transaction stays in its account."
        account != null -> "Undo the payment and reverse the movement it created in ${before.label(account)}."
        else -> "Undo this record only. Account balances stay the same."
    }
    Text(explanation)
    if (action is Repay && !removing) {
        val ids = action.components.keys.ifEmpty { setOf(action.loan) }
        ids.forEach { id ->
            after.debts[id]?.let { Line("Still outstanding · " + it.person, money(it.due)) }
        }
    }
    if (action is Settlement) {
        val group = before.groups.getValue(action.group)
        val old = group.balances()
        val new = after.groups.getValue(action.group).balances()
        Text(group.definition.title, style = MaterialTheme.typography.titleMedium)
        Text("Positive amounts are owed to the member. Negative amounts are still due.")
        group.members.filter { it.id == action.from || it.id == action.to }.forEach {
            Line(it.name, money(old.getValue(it.id)) + " → " + money(new.getValue(it.id)))
        }
    }
}
