package com.ggervzsss.gasta.app.entry

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

private enum class RecipientStep { Name, Review, Amount, Edit }

@Composable
internal fun PaidForSomeone(initial: Plan, total: Long, store: LedgerStore?, close: () -> Unit, before: Long? = null, home: Dashboard? = null, apply: (Plan) -> Unit) {
    val funding = runCatching { initial.paymentOnly.purchase(total, null) }.getOrNull()
    val limit = funding?.personal ?: 0L
    if (limit <= 0) {
        Panel("Paid for someone", close) {
            val finish = sheetFinish()
            Text(when {
                total <= 0 -> "Enter the expense amount first."
                funding == null -> "Finish choosing your payment sources first."
                else -> "Someone else covered the full amount."
            })
            if (initial.recipients.isNotEmpty()) TextButton({ finish { apply(initial.paymentOnly) } }) { Text("Remove everyone") }
        }
        return
    }
    var plan by rememberSaveable(stateSaver = planSaver) { mutableStateOf(initial) }
    val parts = plan.recipients
    var step by rememberSaveable { mutableStateOf(if (parts.isEmpty()) RecipientStep.Name else RecipientStep.Review) }
    val sample = rememberPeople(store, home, before, step == RecipientStep.Name)
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var fixed by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var keepMine by rememberSaveable { mutableStateOf(false) }
    val current = parts.find { it.id == selected }
    val sum = runCatching { parts.allocated() }.getOrDefault(0L)
    fun change(next: List<Part>, locks: List<String> = emptyList()) {
        plan = plan.withRecipients(next)
        fixed = locks
        step = RecipientStep.Review
    }
    fun choose(part: Part?) {
        selected = part?.id
        step = RecipientStep.Name
    }
    val heading = when (step) {
        RecipientStep.Name -> if (parts.isEmpty()) "Paid for someone" else "Choose person"
        RecipientStep.Review -> "Paid for someone"
        RecipientStep.Amount -> "Amount for others"
        RecipientStep.Edit -> current?.name.orEmpty()
    }
    val returnToReview = parts.isNotEmpty() && step != RecipientStep.Review
    Panel(heading, close, scrollKey = step, stepBack = if (returnToReview) ({ step = RecipientStep.Review }) else null) {
        val finish = sheetFinish()
        when (step) {
            RecipientStep.Name -> {
                var name by rememberSaveable { mutableStateOf(current?.name.orEmpty()) }
                ProtectSheetChanges(name != current?.name.orEmpty())
                val names = recentNames(sample, plan, current?.role ?: parts.lastOrNull()?.role ?: Role.Treat)
                val others = parts.filterNot { it == current }
                val duplicate = others.any { personKey(it.name) == personKey(name) }
                NameInput(name, names.filter { n -> others.none { personKey(it.name) == personKey(n) } }) { name = it }
                if (duplicate) Text("This person is already included.", color = MaterialTheme.colorScheme.error)
                val count = others.size + 1
                val pool = when {
                    keepMine -> limit - limit / (count + 1)
                    parts.size > 1 -> sum
                    else -> limit
                }
                val newPart = remember { Part(parts.lastOrNull()?.role ?: Role.Treat) }.copy(name = name.trim())
                val next = if (current != null) parts.map { if (it == current) it.copy(name = name.trim()) else it }
                    else (parts + newPart).divide(pool, fixed)
                if (next == null) Text("Divide equally or adjust fixed amounts before adding someone.")
                Primary("Continue", name.isNotBlank() && !duplicate && next != null) {
                    change(requireNotNull(next), fixed)
                }
            }
            RecipientStep.Amount -> {
                var text by rememberSaveable { mutableStateOf(sum.decimal()) }
                ProtectSheetChanges(text != sum.decimal())
                Input("Amount (₱)", text, { text = it }, true)
                val value = text.cents() ?: 0L
                val equal = limit - limit / (parts.size + 1)
                Choice("Full amount", money(limit)) { text = limit.decimal() }
                Choice("Keep one equal share for myself", money(limit - equal)) { text = equal.decimal() }
                val next = parts.divide(value, fixed)
                if (value > limit) Text("Only " + money(limit) + " is available from your share.")
                else if (next == null) Text("Leave at least one centavo per person or divide equally again.")
                Primary("Use amount", value in 1..limit && next != null) {
                    keepMine = value == equal
                    change(requireNotNull(next), fixed)
                }
            }
            RecipientStep.Edit -> if (current != null) {
                var text by rememberSaveable { mutableStateOf(current.amount) }
                var role by rememberSaveable { mutableStateOf(current.role) }
                ProtectSheetChanges(text != current.amount || role != current.role)
                Input("Amount (₱)", text, { text = it }, true)
                Treatment(role) { role = it }
                val value = text.cents() ?: 0L
                val changed = value != current.amount.cents()
                val locks = if (changed) (fixed + current.id).distinct() else fixed
                val edited = parts.map { if (it == current) it.copy(amount = value.decimal(), role = role) else it }
                val next = if (changed && value in 1..sum) runCatching { edited.divide(sum, locks) }.getOrNull() else edited
                if (next == null) Text("Leave room for the other shares or divide equally again.")
                Primary("Save share", next != null && value in 1..sum) { change(requireNotNull(next), locks) }
                TextButton({
                    val rest = parts - current
                    val pool = if (keepMine) limit - limit / (rest.size + 1) else sum
                    change(rest.divide(pool, fixed) ?: rest, fixed - current.id)
                }) { Text("Remove person") }
            }
            RecipientStep.Review -> {
                ProtectSheetChanges(plan != initial)
                if (parts.size == 1) {
                    val part = parts.single()
                    Choice(part.name, leading = { PersonInitial(part.name) }) { choose(part) }
                    SingleShare(part, limit) {
                        if (it.amount != part.amount) keepMine = it.amount.cents() == limit / 2
                        change(listOf(it))
                    }
                } else {
                    AllocationRow("Amount for others", "Out of " + money(limit), sum,
                        { Illustration(R.drawable.art_menu_groups) }) { step = RecipientStep.Amount }
                    val active = parts.map { it.role }.distinct().singleOrNull()
                    OptionStrip(listOf("Treat all", "Lend to all"), listOf(Role.Treat, Role.Advance).indexOf(active)) { index ->
                        change(parts.map { it.copy(role = if (index == 0) Role.Treat else Role.Advance) }, fixed)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${parts.size} people", Modifier.weight(1f))
                        TextButton({ parts.divide(sum)?.let { change(it) } }) { Text("Divide equally") }
                    }
                    Column {
                        parts.forEach { part ->
                            val caption = part.role.label + if (part.id in fixed) " · Fixed" else ""
                            AllocationRow(part.name, caption, part.amount.cents() ?: 0L) {
                                selected = part.id
                                step = RecipientStep.Edit
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton({ choose(null) }) { Text("+ Add another person") }
                    TextButton({ finish { apply(initial.paymentOnly) } }) { Text(if (parts.size == 1) "Remove" else "Clear all") }
                }
                val result = runCatching { plan.purchase(total, null) }
                val purchase = result.getOrNull()
                if (purchase == null) Text(result.exceptionOrNull()?.message ?: "Check amounts.", color = MaterialTheme.colorScheme.error)
                else {
                    if (purchase.advanced.isNotEmpty()) Line("Owed to me", money(purchase.advanced.map { it.cents }.total()))
                    Line("My spending", money(purchase.personal))
                    if (purchase.treated.isNotEmpty()) Line("Including treats", money(purchase.treated.map { it.cents }.total()))
                }
                Primary("Apply", purchase != null) { finish { apply(plan) } }
            }
        }
    }
}

@Composable
private fun SingleShare(part: Part, limit: Long, change: (Part) -> Unit) {
    val half = limit / 2
    var custom by rememberSaveable(part.id) { mutableStateOf(part.amount.cents() !in listOf(half, limit)) }
    val selected = if (custom) 2 else if (part.amount.cents() == limit) 1 else 0
    Text("Amount for " + part.name, style = MaterialTheme.typography.titleSmall)
    OptionStrip(listOf("Half\n" + money(half), "All\n" + money(limit), "Custom"), selected) {
        custom = it == 2
        if (!custom) change(part.copy(amount = (if (it == 0) half else limit).decimal()))
    }
    if (custom) Input("Amount (₱)", part.amount, { change(part.copy(amount = it)) }, true)
    Treatment(part.role) { change(part.copy(role = it)) }
}

@Composable
private fun Treatment(selected: Role, change: (Role) -> Unit) {
    Column {
        listOf(Role.Treat, Role.Advance).forEach { role ->
            val treat = role == Role.Treat
            Row(Modifier.fillMaxWidth().selectable(selected == role, onClick = { change(role) })
                .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Illustration(if (treat) R.drawable.art_treat else R.drawable.art_menu_loans)
                Column(Modifier.weight(1f)) {
                    Text(role.label, style = MaterialTheme.typography.titleMedium)
                    Text(if (treat) "No repayment expected" else "They’ll pay me back", style = MaterialTheme.typography.bodySmall)
                }
                RadioButton(selected == role, null)
            }
        }
    }
}
