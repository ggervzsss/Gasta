package com.ggervzsss.gasta.app

import com.ggervzsss.gasta.app.design.displayDate
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId


@Composable
fun ClosedDayPanel(
    model: GastaModel, home: Dashboard, change: ClosedDayChange,
    cancel: () -> Unit, ready: (Command) -> Unit,
) {
    var current by remember(change) { mutableStateOf(change) }
    key(current.day) {
        AllocationPanel(model, home, current, cancel) { command ->
            val following = current.nextDay
            if (following != null) current = following.copy(command = command)
            else ready(command)
        }
    }
}

@Composable
private fun AllocationPanel(
    model: GastaModel, home: Dashboard, change: ClosedDayChange,
    cancel: () -> Unit, ready: (Command) -> Unit,
) {
    val p = home.position
    val zone = ZoneId.systemDefault()
    var choice by rememberSaveable { mutableStateOf("") }
    val values = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String, String>() }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var claims by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var summary by remember { mutableStateOf<DailyCash?>(null) }
    LedgerRead(change.day, home.cursor.revision) {
        claims = model.store.claims(change.day)
        summary = dailyCash(change.day, model.store.all(Period(change.day, change.day)))
    }
    fun choose(name: String) {
        choice = name
        values.clear()
        selected = null
    }
    fun check(build: () -> Command) {
        model.launchChecked {
            val cmd = build()
            if (change.nextDay == null) model.store.preview(cmd)
            ready(cmd)
        }
    }
    Panel("Review closed day", cancel) {
        Text("Budget day · " + change.day.displayDate(), style = MaterialTheme.typography.titleMedium)
        val original = summary
        if (original == null) {
            com.ggervzsss.gasta.app.design.LoadingStatus("Checking recorded allocations")
            return@Panel
        }
        Line("Original closing cash", money(original.closingCash))
        Line("Change in closing cash", money(change.delta))
        val revised = runCatching { Math.addExact(original.closingCash, change.delta) }.getOrNull()
        if (revised != null) Line("Revised closing cash", money(revised))
        if (change.nextDay != null) Text("You’ll also review ${change.nextDay?.day} before saving.")
        if (choice != "less") claims.forEach { entry ->
            val claim = entry.action as Claim
            Line(entry.day.displayDate() + " · " + p.label(claim.destination), money(claim.cents))
        }
        if (change.needed > 0) {
            Line("Amount to reconcile", money(change.needed))
            Text("Which amount actually moved?")
            Choice("I transferred less", "Correct the recorded leftover too", choice == "less") { choose("less") }
            val editingPurchase = (change.command.add + change.command.replace).any { it.action is Purchase }
            if (editingPurchase) Choice("The transfer was right", "Choose how you paid the difference", choice == "keep") { choose("keep") }
            else Text("If the transfer was right, keep editing and correct the original amount or source.")
            if (choice == "keep") {
                BalancePicker(p, selected, { selected = it }, includeCash = false)
                Text("This records the original payment from that account on ${change.day}.")
                Primary("Review payment", selected != null) { check { change.correctSource(requireNotNull(selected)) } }
            } else if (choice == "less") {
                for (entry in claims) {
                    val claim = entry.action as Claim
                    val name = entry.day + " · " + p.label(claim.destination)
                    Line(name, money(claim.cents))
                    Input("Reduce by (₱)", values[entry.id].orEmpty(), { values[entry.id] = it }, true)
                    val reduce = values[entry.id]?.cents() ?: 0L
                    if (reduce > claim.cents) Text("Reduce by at most ${money(claim.cents)}.", color = MaterialTheme.colorScheme.error)
                    else if (reduce > 0L) Line("Revised amount", money(claim.cents - reduce))
                }
            }
        } else {
            Line("Extra leftover", money(change.allocate))
            Text("Assign it all. Previous allocations will stay as recorded.")
            if (home.active) Input("Add to today (₱)", values[CASH].orEmpty(), { values[CASH] = it }, true)
            p.accounts.filterValues { !it.archived }.forEach { (id, account) ->
                Input("Save to ${account.name} (₱)", values[id].orEmpty(), { values[id] = it }, true)
            }
        }
        if (choice == "less" || change.allocate > 0) {
            val amounts = values.filterValues { it.isNotBlank() }.mapValues { it.value.cents() ?: -1L }
            val sum = runCatching { amounts.values.total() }.getOrNull()
            val target = maxOf(change.allocate,change.needed)
            val valid = sum != null && amounts.values.all { it > 0 } && claims.all {
                (amounts[it.id] ?: 0L) <= (it.action as Claim).cents
            }
            if (valid) {
                if (sum > target) Line("Over by", money(sum - target))
                else Line("Unassigned", money(target - sum))
            }
            Primary(if (change.nextDay == null) "Review changes" else "Review next day", valid && sum == target) {
                check {
                    if (change.allocate > 0) change.distribute(amounts, model.clock.instant(), zone)
                    else change.reviseClaims(claims, amounts)
                }
            }
        }
        TextButton(cancel) { Text("Keep editing") }
    }
}

@Composable
fun ChangedBalances(home: Dashboard, result: Commit, debtLabels: Map<String, String> = emptyMap()) {
    val before = home.position
    val after = result.cursor.position.on(home.today)
    Line("Available cash", money(before.available) + " → " + money(after.available))
    before.accounts.forEach { (key, account) ->
        val new = after.accounts[key]?.balance
        if (new != account.balance) Line(account.name, money(account.balance) + " → " + (new?.let(::money) ?: "Removed"))
    }
    (before.debts.keys + after.debts.keys).forEach { key ->
        val from = before.debts[key]
        val to = after.debts[key]
        if (from != to) {
            val debt = requireNotNull(to ?: from)
            val label = debtLabels[key] ?: if (debt.direction == Direction.IOwe) "You owe ${debt.person}" else "${debt.person} owes you"
            Line(label, money(from?.due ?: 0) + " → " + money(to?.due ?: 0))
        }
    }
    result.changed.forEach { row ->
        val a = row.entry.action as? Claim ?: return@forEach
        Line("From ${a.fromDay} to ${after.label(a.destination)}", money(a.cents))
    }
}
