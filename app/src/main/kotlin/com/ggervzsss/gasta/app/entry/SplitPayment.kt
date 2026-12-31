package com.ggervzsss.gasta.app.entry

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.accounts.AccountPreview
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun AllocationRow(name: String, caption: String, cents: Long, art: @Composable () -> Unit = {
    PersonInitial(name)
}, edit: () -> Unit) {
    val amount = money(cents)
    val stack = amount.length > 13 || LocalDensity.current.fontScale >= 1.3f
    Surface(edit, color = androidx.compose.ui.graphics.Color.Transparent) {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
            art()
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (stack) Text(amount, style = MaterialTheme.typography.titleMedium)
            }
            if (!stack) Text(amount, style = MaterialTheme.typography.titleMedium, color = LocalGastaColors.current.amount)
            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp))
        }
    }
    HorizontalDivider(color = LocalGastaColors.current.hairline)
}

@Composable
internal fun SplitSummary(
    pos: Position, plan: Plan, total: Long, add: () -> Unit, balance: (String) -> Unit,
    person: (Part) -> Unit, editHeld: () -> Unit, apply: (Plan) -> Unit,
) {
    val fixed = plan.fixedTotal()
    val amount = if (total > 0) total else fixed ?: 0L
    val rest = amount - (fixed ?: 0L)
    val result = runCatching { plan.paymentOnly.purchase(amount, null) }.getOrNull()
    MoneyTotal("Total expense", amount)
    if (total == 0L) Text("Add amounts to build the expense total.")
    Column {
        (listOfNotNull(plan.primary) + plan.portions.keys).forEach { id ->
            val account = pos.accounts[id]
            val auto = id == plan.primary
            val caption = when {
                auto -> "Covers the remainder"
                id == CASH -> "Budget"
                account?.kind == AccountType.Cash -> "Cash wallet"
                account?.kind == AccountType.Wallet -> "E-wallet"
                else -> "Bank account"
            }
            AllocationRow(if (id == CASH) "Daily budget" else pos.label(id), caption,
                if (auto) rest.coerceAtLeast(0) else plan.portions[id]?.cents() ?: 0L, {
                    if (account != null) AccountPreview(account) else Illustration(R.drawable.art_wallet)
                }) { balance(id) }
        }
        plan.held?.let { part ->
            AllocationRow(pos.funds[part.fund]?.title ?: "Held funds", pos.label(part.account) + " · Held funds",
                part.cents, { Illustration(R.drawable.art_shield) }, editHeld)
        }
        plan.funders.forEach { part ->
            AllocationRow(part.name, part.role.label, part.amount.cents() ?: 0L) { person(part) }
        }
    }
    TextButton(add, Modifier.fillMaxWidth()) { Text("+ Add source") }
    val missing = result?.sources?.keys?.any { if (it == CASH) pos.cashDay == null else it !in pos.accounts } == true
    when {
        fixed == null -> Text("Check the source amounts.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        missing -> Text("Replace the unavailable source.", color = MaterialTheme.colorScheme.error)
        rest < 0 -> Line("Over by", money(-rest))
        total > 0 -> Line("Remaining", money(if (plan.primary != null) 0 else rest))
    }
    Primary("Apply split", result != null && !missing && fixed != null) {
        apply(if (rest == 0L) plan.copy(primary = null) else plan)
    }
}

@Composable
internal fun NameInput(value: String, names: List<String>, change: (String) -> Unit) {
    var picked by rememberSaveable { mutableStateOf(false) }
    Input("Name", value, { picked = false; change(it) })
    if (picked) return
    val matches = names.filter { it.contains(value.trim(), ignoreCase = true) && personKey(it) != personKey(value) }
    SuggestionList("Recent", matches.take(4), people = true) {
        change(it)
        picked = true
    }
}

@Composable
private fun AmountInput(text: String, total: Long, remaining: Long, change: (String) -> Unit) {
    Input("Amount (₱)", text, change, true)
    if (total > 0) Row {
        if (total > 1) TextButton({ change((total / 2).decimal()) }) { Text("Half") }
        if (remaining > 0) TextButton({ change(remaining.decimal()) }) { Text("Remaining · " + money(remaining)) }
    }
}

@Composable
internal fun SourceEditor(
    original: String?, remaining: Long, total: Long, auto: Boolean, canCover: Boolean,
    remove: (() -> Unit)?, save: (Long, Boolean) -> Unit,
) {
    val initial = original ?: if (auto) remaining.coerceAtLeast(0).decimal() else ""
    var amount by rememberSaveable { mutableStateOf(initial) }
    ProtectSheetChanges(amount != initial)
    val value = amount.cents() ?: 0L
    AmountInput(amount, total, remaining) { amount = it }
    if (canCover && total > 0 && remaining > 0) {
        Choice("Cover the remainder", money(remaining), auto) { save(remaining, true) }
    }
    Primary(if (remove != null) "Save amount" else "Add source", value > 0 && (total == 0L || value <= total)) {
        save(value, false)
    }
    if (remove != null) TextButton(remove) { Text("Remove source") }
}

@Composable
internal fun FundingPerson(
    role: Role, original: Part?, split: Boolean, total: Long, remaining: Long, names: List<String>,
    others: List<Part>, remove: () -> Unit, save: (Part) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(original?.name.orEmpty()) }
    var amount by rememberSaveable { mutableStateOf(original?.amount.orEmpty()) }
    ProtectSheetChanges(name != original?.name.orEmpty() || amount != original?.amount.orEmpty())
    Text(when (role) {
        Role.Borrow -> "You’ll owe this amount."
        Role.TreatReceived -> "They paid for you. You don’t owe them anything."
        else -> "They paid directly. No repayment is due."
    })
    NameInput(name, names) { name = it }
    if (split) AmountInput(amount, total, remaining) { amount = it }
    else Line(role.label, if (total > 0) money(total) else "Full expense")
    val duplicate = split && others.any { it.role == role && personKey(it.name) == personKey(name) }
    val value = amount.cents() ?: 0L
    if (duplicate) Text("Edit the existing source for this person.", color = MaterialTheme.colorScheme.error)
    val action = when {
        split -> if (original == null) "Add source" else "Save source"
        role == Role.TreatReceived -> "Use treat"
        else -> "Use borrowed money"
    }
    Primary(action, !duplicate && name.isNotBlank() && (!split || value > 0 && (total == 0L || value <= total))) {
        save((original ?: Part(role)).copy(name = name.trim(), amount = if (split) amount else total.decimal()))
    }
    if (split && original != null) TextButton(remove) { Text("Remove source") }
}
