package com.ggervzsss.gasta.app.entry

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.accounts.AccountChoice
import com.ggervzsss.gasta.app.accounts.AccountPreview
import com.ggervzsss.gasta.app.accounts.SourceAmount
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.settings.ToggleRow
import com.ggervzsss.gasta.ledger.*

internal fun Plan.sourceLabel(position: Position, purchase: Purchase?): String = when {
    purchase?.sources?.isEmpty() == true && people.singleOrNull()?.role == Role.Borrow -> "Borrow"
    portions.isNotEmpty() || people.any { it.role != Role.Advance } -> "Split payment"
    primary == CASH -> "Daily budget"
    primary != null -> position.label(primary)
    else -> "Choose an account"
}

@Composable
fun PlanPanel(
    pos: Position, cents: Long, initial: Plan, dismiss: () -> Unit,
    historical: Boolean = false, apply: (Plan) -> Unit,
) {
    var plan by rememberSaveable(stateSaver = planSaver) { mutableStateOf(initial) }
    val fullLoan = plan.people.singleOrNull()?.let { it.role == Role.Borrow && it.amount.cents() == cents } == true
    var split by rememberSaveable {
        mutableStateOf(initial.portions.isNotEmpty() || (!fullLoan && initial.people.any { it.role != Role.Advance }))
    }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var includeMe by rememberSaveable { mutableStateOf(true) }
    val accounts = remember(pos.accounts, historical) { pos.accounts.filterValues { historical || !it.archived } }
    val lending = plan.people.filter { it.role == Role.Advance }
    fun changeSource(id: String) {
        plan = plan.copy(primary = id, portions = plan.portions - id,
            people = if (!split && fullLoan) emptyList() else plan.people)
        choosing = false
    }
    Panel("Pay from", dismiss) {
        if (historical) Text("Gasta checks balances at the original purchase time before posting.")
        if (cents > 0) {
            OptionStrip(listOf("Single", "Split"), if (split) 1 else 0) { index ->
                split = index == 1
                choosing = false
                adding = false
            }
        }
        // Never silently drop entered shares when switching modes.
        val mixed = !split && (plan.portions.isNotEmpty() || (!fullLoan && plan.people.any { it.role != Role.Advance }))
        if (mixed) {
            Text("This payment has several sources. Keep the split or clear its amounts and participants.")
            TextButton({ plan = Plan(plan.primary) }) { Text("Clear split") }
            Primary("Keep split") { split = true }
            return@Panel
        }
        val selected = plan.primary.takeUnless { !split && fullLoan }
        if (pos.cashDay != null) Choice("Daily budget", if (historical) pos.cashDay.orEmpty() else money(pos.available),
            selected == CASH, leading = { Illustration(R.drawable.art_wallet) }) { changeSource(CASH) }
        if (accounts.isNotEmpty()) {
            val current = accounts[selected]
            Choice("Account", current?.name ?: "Choose an account", current != null,
                leading = {
                    if (current == null) Illustration(R.drawable.art_deposit) else AccountPreview(current)
                }) { choosing = !choosing; adding = false }
            if (choosing) AccountChoices(accounts, selected, historical, ::changeSource)
        }
        if (cents <= 0) {
            Text("Enter an amount to split, borrow or track lending.")
            Primary("Done") { apply(plan) }
            return@Panel
        }
        if (split) {
            Text("The selected balance pays the remainder.", style = MaterialTheme.typography.bodyMedium)
            val sources = listOfNotNull(CASH.takeIf { pos.cashDay != null }) + accounts.keys
            val compact = sources.size > 3
            val fields = if (compact) plan.portions.keys.toList() else (sources + plan.portions.keys).distinct()
            fields.filterNot { it == plan.primary }.forEach { id ->
                key(id) {
                    SourceAmount(accounts[id], pos.label(id), plan.portions[id].orEmpty()) {
                        plan = plan.copy(portions = if (!compact && it.isBlank()) plan.portions - id else plan.portions + (id to it))
                    }
                    if (compact) TextButton({ plan = plan.copy(portions = plan.portions - id) }) { Text("Remove source") }
                }
            }
            if (compact && sources.any { it != plan.primary && it !in plan.portions }) {
                TextButton({ adding = !adding; choosing = false }) {
                    Text(if (adding) "Cancel selection" else "+ Add source")
                }
                if (adding) {
                    fun add(id: String) {
                        plan = plan.copy(portions = plan.portions + (id to ""))
                        adding = false
                    }
                    if (CASH in sources && plan.primary != CASH && CASH !in plan.portions) {
                        Choice("Daily budget") { add(CASH) }
                    }
                    AccountChoices(accounts.filterKeys { it != plan.primary && it !in plan.portions }, null,
                        historical, ::add)
                }
            }
        }
        if (split || lending.isEmpty()) {
            if (split || !fullLoan) Choice("Borrow", "I owe someone") {
                plan = plan.copy(people = plan.people + Part(Role.Borrow, amount = if (split) "" else cents.decimal()))
            } else Text("Borrowed money does not reduce your daily budget.")
            if (split) Choice("External", "Someone contributed without repayment") {
                plan = plan.copy(people = plan.people + Part(Role.Contribution))
            }
        }
        if (split || !fullLoan) {
            ToggleRow("Track as lending", lending.isNotEmpty()) { on ->
                plan = plan.copy(people = if (on) plan.people + Part(Role.Advance)
                    else plan.people.filterNot { it.role == Role.Advance })
            }
        }
        plan.people.forEach { p ->
            key(p.id) {
                fun update(part: Part) { plan = plan.copy(people = plan.people.map { if (it.id == p.id) part else it }) }
                Text(p.role.label, style = MaterialTheme.typography.titleMedium)
                Input("Name", p.name, { update(p.copy(name = it)) })
                if (!split && fullLoan) Line("Borrowed", money(cents))
                else Input("Amount (₱)", p.amount, { update(p.copy(amount = it)) }, true)
                TextButton({ plan = plan.copy(people = plan.people - p) }) { Text("Remove person") }
            }
        }
        if (lending.isNotEmpty()) {
            TextButton({ plan = plan.copy(people = plan.people + Part(Role.Advance)) }) { Text("+ Add person") }
            val ownPayment = runCatching {
                plan.copy(people = plan.people - lending.toSet()).purchase(cents, null).sources.values.total()
            }.getOrNull()
            val count = lending.size + if (includeMe) 1 else 0
            ToggleRow("Include my share", includeMe) { includeMe = it }
            TextButton(enabled = ownPayment != null && ownPayment >= count, onClick = {
                val amounts = splitEqually(requireNotNull(ownPayment), count)
                val shares = lending.mapIndexed { i, part -> part.id to amounts[i].decimal() }.toMap()
                plan = plan.copy(people = plan.people.map { part ->
                    shares[part.id]?.let { part.copy(amount = it) } ?: part
                })
            }) { Text("Divide equally") }
        }
        val result = runCatching { plan.purchase(cents, null) }
        result.getOrNull()?.let { purchase ->
            purchase.sources.forEach { (id, amount) -> Line(pos.label(id), money(amount)) }
            if (plan.people.isNotEmpty()) {
                Line("My share", money(purchase.personal))
                Line("I pay", money(purchase.sources.values.total()))
            }
        } ?: Text(result.exceptionOrNull()?.message ?: "Check amounts", color = MaterialTheme.colorScheme.error)
        val missing = result.getOrNull()?.sources?.keys?.any {
            if (it == CASH) pos.cashDay == null else it !in accounts
        } == true
        if (missing) Text("Choose an available balance for the remainder.", color = MaterialTheme.colorScheme.error)
        Primary("Done", result.isSuccess && !missing) { apply(plan) }
    }
}

@Composable
private fun AccountChoices(accounts: Map<String, Account>, selected: String?, historical: Boolean, choose: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    SearchField(query, "Search accounts") { query = it }
    val matches = accounts.filterValues { it.name.contains(query.trim(), ignoreCase = true) }
    if (matches.isEmpty()) Text("No matching accounts")
    matches.entries.groupBy { it.value.kind }.forEach { (kind, group) ->
        Text(when (kind) {
            AccountType.Bank -> "Bank accounts"
            AccountType.Wallet -> "E-wallets"
            AccountType.Cash -> "Cash wallets"
        }, style = MaterialTheme.typography.labelMedium)
        group.forEach { (id, account) ->
            AccountChoice(account, if (historical) "" else money(account.balance), id == selected) { choose(id) }
        }
    }
}
