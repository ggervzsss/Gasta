package com.ggervzsss.gasta.app.budget

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.activity.all
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId

private enum class Allocation { ReduceTransfer, ChangeSource }

@Composable
fun ClosedDayPanel(
    model: GastaModel, home: Dashboard, change: ClosedDayChange,
    cancel: () -> Unit, ready: (Pair<Command, Commit>) -> Unit,
) {
    var current by remember(change) { mutableStateOf(change) }
    key(current.day) {
        AllocationPanel(model, home, current, current != change, cancel) { command ->
            val following = current.nextDay
            if (following != null) current = following.copy(command = command)
            else ready(command to model.store.preview(command))
        }
    }
}

@Composable
private fun AllocationPanel(
    model: GastaModel, home: Dashboard, change: ClosedDayChange, earlierEdits: Boolean,
    cancel: () -> Unit, ready: suspend (Command) -> Unit,
) {
    val p = home.position
    val zone = ZoneId.systemDefault()
    var choice by rememberSaveable { mutableStateOf<Allocation?>(null) }
    val values = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String, String>() }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var claims by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var summary by remember { mutableStateOf<DailyCash?>(null) }
    LedgerRead(change.day, home.cursor.revision) {
        claims = model.store.claims(change.day)
        summary = dailyCash(change.day, model.store.all(Period(change.day, change.day)))
    }
    fun check(build: () -> Command) {
        model.launchChecked { ready(build()) }
    }
    Panel("Review closed day", cancel) {
        ProtectSheetChanges(earlierEdits || selected != null || values.values.any { it.isNotEmpty() })
        Text("Budget day · " + change.day.displayDate(), style = MaterialTheme.typography.titleMedium)
        val original = summary
        if (original == null) {
            LoadingStatus("Checking recorded allocations")
            return@Panel
        }
        Line("Original closing cash", money(original.closingCash))
        Line("Change in closing cash", money(change.delta))
        val revised = runCatching { Math.addExact(original.closingCash, change.delta) }.getOrNull()
        if (revised != null) Line("Revised closing cash", money(revised))
        if (change.nextDay != null) Text("You’ll also review ${change.nextDay?.day} before saving.")
        if (choice != Allocation.ReduceTransfer) claims.forEach { entry ->
            val claim = entry.action as Claim
            Line(entry.day.displayDate() + " · " + p.label(claim.destination), money(claim.cents))
        }
        if (change.needed > 0) {
            Line("Amount to reconcile", money(change.needed))
            Text("Which amount actually moved?")
            Choice("I transferred less", "Correct the recorded leftover too", choice == Allocation.ReduceTransfer) { choice = Allocation.ReduceTransfer }
            val editingPurchase = (change.command.add + change.command.replace).any { it.action is Purchase }
            if (editingPurchase) Choice("The transfer was right", "Choose how you paid the difference", choice == Allocation.ChangeSource) { choice = Allocation.ChangeSource }
            else Text("If the transfer was right, keep editing and correct the original amount or source.")
            if (choice == Allocation.ChangeSource) {
                BalancePicker(p, selected, { selected = it }, includeCash = false)
                Text("This records the original payment from that account on ${change.day}.")
                Primary("Review payment", selected != null) { check { change.correctSource(requireNotNull(selected)) } }
            } else if (choice == Allocation.ReduceTransfer) {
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
            Line("Extra carry-over", money(change.allocate))
            if (!home.active) Text("Start today’s budget first to receive the carry-over.")
            else {
                Text("The difference goes into today’s budget. Earlier transfers stay as recorded.")
                Primary(if (change.nextDay == null) "Review changes" else "Review next day") {
                    check { change.distribute(mapOf(CASH to change.allocate), model.clock.instant(), zone) }
                }
            }
        }
        if (choice == Allocation.ReduceTransfer) {
            val amounts = values.filterValues { it.isNotBlank() }.mapValues { it.value.cents() ?: -1L }
            val sum = runCatching { amounts.values.total() }.getOrNull()
            val target = change.needed
            val valid = sum != null && amounts.values.all { it > 0 } && claims.all {
                (amounts[it.id] ?: 0L) <= (it.action as Claim).cents
            }
            if (valid) {
                if (sum > target) Line("Over by", money(sum - target))
                else Line("Unassigned", money(target - sum))
            }
            Primary(if (change.nextDay == null) "Review changes" else "Review next day", valid && sum == target) {
                check { change.reviseClaims(claims, amounts) }
            }
        }
        TextButton(guardedExit(cancel)) { Text("Back to entry") }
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
    (before.funds.keys + after.funds.keys).forEach { key ->
        val from = before.funds[key]
        val to = after.funds[key]
        if (from?.balances != to?.balances) {
            val fund = requireNotNull(to ?: from)
            (from?.balances.orEmpty().keys + to?.balances.orEmpty().keys).forEach { id ->
                val old = from?.at(id) ?: 0L
                val new = to?.at(id) ?: 0L
                if (old != new) Line("Held · ${fund.title} · ${before.label(id)}", money(old) + " → " + money(new))
            }
        }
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
