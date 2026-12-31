package com.ggervzsss.gasta.app.accounts

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.entry.Timestamp
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun FundTime(model: GastaModel, at: Long?, change: (Long) -> Unit) {
    var show by rememberSaveable { mutableStateOf(false) }
    Timestamp(timeLabel(at)) { show = true }
    if (show) TimePanel(at ?: model.clock.millis(), model.clock.millis(), { show = false }, "Transaction time") {
        change(it)
        show = false
    }
}

@Composable
internal fun EditFund(id: String, model: GastaModel, home: Dashboard, busy: Boolean, close: () -> Unit) {
    val fund = home.position.funds.getValue(id)
    var owner by rememberSaveable { mutableStateOf(fund.owner) }
    var purpose by rememberSaveable { mutableStateOf(fund.purpose) }
    val dirty = owner.trim() != fund.owner || purpose.trim() != fund.purpose
    Panel("Edit fund", close) {
        ProtectSheetChanges(dirty)
        Input("From", owner, { owner = it })
        Input("Purpose (optional)", purpose, { purpose = it })
        Primary("Save changes", dirty && !busy && owner.isNotBlank()) {
            model.launchChecked {
                val original = requireNotNull(model.store.detail(id)).entry
                val action = (original.action as FundEntry).copy(owner = owner.trim(), purpose = purpose.trim())
                model.submit(home.command(replace = listOf(original.copy(action = action)), reason = "Edit held fund"), close)
            }
        }
    }
}

@Composable
internal fun FundActionPanel(
    account: String, id: String, initial: FundKind, model: GastaModel, home: Dashboard, busy: Boolean, close: () -> Unit,
) {
    val p = home.position
    val fund = p.funds.getValue(id)
    val moving = initial == FundKind.Transfer
    val status = initial == FundKind.Complete || initial == FundKind.Reopen
    var kind by rememberSaveable { mutableStateOf(initial) }
    val keeping = kind == FundKind.Keep
    var from by rememberSaveable { mutableStateOf(account) }
    val others = p.orderedAccounts().filterValues { !it.archived }
    val first = others.keys.firstOrNull { it != account }
    var to by rememberSaveable { mutableStateOf(first) }
    val available = fund.at(from)
    val preset = rememberSaveable { if (moving || status) "" else available.decimal() }
    var amount by rememberSaveable { mutableStateOf(preset) }
    var at by rememberSaveable { mutableStateOf<Long?>(null) }
    val cents = amount.cents() ?: 0L
    val valid = cents in 1..available && (!moving || to != null && to != from)
    val button = when (kind) {
        FundKind.Transfer -> "Record transfer"
        FundKind.Complete -> "Complete fund"
        FundKind.Reopen -> "Reopen fund"
        FundKind.Keep -> "Confirm as mine"
        else -> "Record return"
    }
    Panel(if (status) button else if (moving) "Transfer" else "Remaining funds", close, action = {
        if (!status) FundTime(model, at) { at = it }
    }) {
        ProtectSheetChanges(amount != preset || kind != initial || at != null || from != account || to != first)
        MoneyHero(R.drawable.art_home, fund.title + " · " + fund.owner, available)
        if (status) Text(if (fund.completed) "Return this fund to Active." else "Move this fund to Completed and keep its history.")
        else {
            if (moving) {
                fun caption(key: String) = p.label(key) + " · " + money(fund.at(key)) + " held"
                BalanceField("From", p, from, { if (it != null) from = it }, except = to, special = caption(from),
                    held = fund)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    IconButton({
                        val old = from
                        from = requireNotNull(to)
                        to = old
                    }, enabled = to != null && fund.at(to.orEmpty()) > 0L) {
                        Icon(painterResource(R.drawable.ic_transfer), "Reverse direction", Modifier.rotate(90f))
                    }
                }
                BalanceField("To", p, to, { to = it }, except = from, special = to?.let(::caption), held = fund)
                if (first == null) Text("Add another account to transfer held funds.")
            } else {
                Line(p.label(from), money(p.balance(from)))
                OptionStrip(listOf("Return funds", "Make mine"), if (keeping) 1 else 0) {
                    kind = if (it == 1) FundKind.Keep else FundKind.Return
                }
            }
            Input("Amount (₱)", amount, { amount = it }, true)
            if (cents > available) Text("Only ${money(available)} is held here.")
            if (moving) {
                Text("Held after transfer", style = MaterialTheme.typography.titleMedium)
                if (valid) {
                    Line(p.label(from), money(available - cents))
                    to?.let { Line(p.label(it), money(fund.at(it) + cents)) }
                }
                MoneyTotal("Total held for " + fund.owner, fund.remaining)
            } else {
                Text(if (keeping) "Counts as money in. Your account balance stays the same."
                    else "Record money returned to ${fund.owner}. This stays out of your spending.",
                    style = MaterialTheme.typography.bodySmall)
                if (valid) {
                    Line("Still held here", money(available - cents))
                    Line("Your money", money(p.spendable(from) + if (keeping) cents else 0))
                }
                MoneyTotal(p.label(from) + " after", (p.balance(from) - if (keeping) 0 else cents).takeIf { valid })
            }
        }
        Primary(button, !busy && (status || valid)) {
            val action = FundEntry(from, kind, cents, id, destination = to.takeIf { moving })
            model.submit(home.command(add = listOf(model.entry(action, at = at ?: model.clock.millis()))), close)
        }
    }
}
