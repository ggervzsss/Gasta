package com.ggervzsss.gasta.app.entry

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.accounts.AccountPreview
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun FundSource(
    position: Position, account: String, total: Long, plan: Plan, historical: Boolean, adding: Boolean,
    select: (Plan) -> Unit, update: (Plan) -> Unit,
) {
    val bank = position.accounts[account] ?: return
    val funds = position.funds.filterValues { account in it.balances && (historical || !it.completed && it.at(account) > 0) }
    val current = plan.held?.takeIf { it.account == account }
    var fund by rememberSaveable { mutableStateOf(current?.fund ?: funds.keys.singleOrNull().takeIf { adding }) }
    var split by rememberSaveable { mutableStateOf(adding || current != null && plan.primary == account) }
    val initial = current?.cents?.takeIf { it > 0 }?.decimal().orEmpty()
    var raw by rememberSaveable { mutableStateOf(initial) }
    ProtectSheetChanges(raw != initial)
    AccountPreview(bank)
    Line(bank.name, if (historical) "At purchase time" else money(bank.balance))
    if (!adding) {
        OptionStrip(listOf("One source", "Split"), if (split) 1 else 0) {
            split = it == 1
            if (split && fund == null) fund = funds.keys.singleOrNull()
        }
        if (!split) Choice("My money", if (historical) "" else money(position.spendable(account)),
            selected = fund == null, leading = { Illustration(R.drawable.art_wallet) }) { fund = null }
    }
    Text("Held funds", style = MaterialTheme.typography.titleMedium)
    funds.forEach { (id, f) ->
        val owner = if (f.title == f.owner) "" else f.owner
        val caption = listOfNotNull(owner.ifBlank { null }, if (historical) null else money(f.at(account))).joinToString(" · ")
        Choice(f.title, caption, id == fund, leading = { Illustration(R.drawable.art_home) }) { fund = id }
    }
    if (split) Input("From held funds (₱)", raw, { raw = it }, true)
    val amount = if (split) raw.cents() ?: 0L else if (fund != null) total else 0L
    val available = fund?.let { funds[it]?.at(account) } ?: position.spendable(account)
    val valid = (!split || fund != null && amount > 0 && (total == 0L || amount <= total)) &&
        (historical || (if (fund == null) total else amount) <= available &&
            (adding || fund == null || total - amount <= position.spendable(account)))
    if (!adding) {
        Line("Expense", money(total))
        MoneyTotal("Your spending", (total - amount).takeIf { it >= 0 })
    }
    if (!valid && !historical && (!split || raw.isNotBlank())) Text("Check the amount and available funds.")
    Primary(if (adding) "Apply amount" else "Use payment source", valid) {
        val share = fund?.let { HeldShare(it, account, if (split) amount else 0L) }
        if (adding) update(plan.copy(held = share))
        else select(Plan(if (fund == null || split && (total == 0L || amount < total)) account else null,
            people = plan.recipients, held = share))
    }
    if (adding && current != null) TextButton({ update(plan.copy(held = null)) }) { Text("Remove source") }
}
