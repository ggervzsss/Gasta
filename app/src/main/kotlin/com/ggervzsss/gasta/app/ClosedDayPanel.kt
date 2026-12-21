package com.ggervzsss.gasta.app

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
    val p = home.position
    val zone = ZoneId.systemDefault()
    var choice by rememberSaveable { mutableStateOf("") }
    val values = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String, String>() }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var claims by remember { mutableStateOf<List<Entry>>(emptyList()) }
    LedgerRead(change.day) { claims = model.store.claims(change.day) }
    fun choose(name: String) {
        choice = name
        values.clear()
        selected = null
    }
    fun check(build: () -> Command) {
        model.launchChecked {
            val cmd = build()
            model.store.preview(cmd)
            ready(cmd)
        }
    }
    Panel("Review closed day", cancel) {
        Text(change.day)
        Line("Change in closing cash", money(change.delta))
        if (change.needed > 0) {
            Line("Already assigned", money(change.needed))
            Text("Which amount actually moved?")
            Choice("I transferred less", "Correct the recorded leftover too", choice == "less") { choose("less") }
            Choice("The transfer was right", "Choose how you paid the difference", choice == "keep") { choose("keep") }
            if (choice == "keep") {
                BalancePicker(p, selected, { selected = it }, includeCash = false)
                Text("This records the original payment from that account on ${change.day}.")
                Primary("Review payment", selected != null) { check { change.correctSource(requireNotNull(selected)) } }
            } else if (choice == "less") {
                for (entry in claims) {
                    val claim = entry.action as Claim
                    val name = if (claim.destination == CASH) "Carried to ${entry.day}" else p.label(claim.destination)
                    Line(name, money(claim.cents))
                    Input("Reduce by (₱)", values[entry.id].orEmpty(), { values[entry.id] = it }, true)
                    val reduce = values[entry.id]?.cents() ?: 0L
                    if (reduce > 0L) Line("Revised amount", money(claim.cents - reduce))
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
            val valid = sum != null && amounts.values.all { it > 0 }
            if (valid) Line("Unassigned", money(target - sum))
            Primary("Review changes", valid && sum == target) {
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
fun ChangedBalances(home: Dashboard, result: Commit) {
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
        if (from != to) Line((to ?: from)!!.person, money(from?.due ?: 0) + " → " + money(to?.due ?: 0))
    }
    result.changed.forEach { row ->
        val a = row.entry.action as? Claim ?: return@forEach
        Line("From ${a.fromDay} to ${after.label(a.destination)}", money(a.cents))
    }
}
