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

import com.ggervzsss.gasta.app.home.title

@Composable
fun SetupPanel(model: GastaModel, home: Dashboard, busy: Boolean, dismiss: () -> Unit) {
    val pos = home.position
    val left = pos.pending.values.total()
    var choice by rememberSaveable { mutableStateOf("") }
    var cash by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    var destination by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    if (creating) {
        CreateAccountPanel(model,home,busy,{ creating = false }) { id ->
            destination = id
            creating = false
        }
        return
    }
    var deposit by remember { mutableStateOf<Command?>(null) }
    val save = when (choice) {
        "Save all" -> left
        "Split" -> amount.cents()
        else -> 0L
    }
    val fresh = if (cash.isBlank()) 0L else cash.cents()
    val carry = save?.takeIf { it <= left }?.let { left - it }
    val total = if (carry != null && fresh != null) runCatching { Math.addExact(fresh, carry) }.getOrNull() else null
    val valid = total != null && (save == 0L || pos.accounts[destination]?.archived == false) &&
        (left == 0L || choice.isNotEmpty()) && (choice != "Split" || save != null && save > 0 && save < left) &&
        (source == null || (fresh ?: 0) <= (pos.accounts[source]?.balance ?: 0L))
    Panel(if (left > 0) "Review leftover" else "Set today’s budget", dismiss) {
        Text(home.today + " · 4 AM Manila", style = MaterialTheme.typography.bodyMedium)
        if (left > 0) {
            pos.pending.forEach { (day, value) -> Line(day, money(value)) }
            listOf("Carry over", "Save all", "Split").forEach { label ->
                Choice(label, selected = label == choice) { choice = label }
            }
            if (choice == "Split") Input("Save (₱)", amount, { amount = it }, true)
            if (choice == "Save all" || choice == "Split") {
                Text("Save to")
                BalancePicker(pos, destination, { destination = it }, false)
                if (pos.accounts.none { !it.value.archived }) Choice("Create an account") { creating = true }
            }
            if (choice.isNotBlank() && carry != null) Line("Carry to today", money(carry))
            if (save != null && save in 1..left && destination != null)
                TextButton({
                    model.launchChecked {
                        val request = home.saveLeftover(model.clock.instant(),ZoneId.systemDefault(),requireNotNull(destination),save)
                        model.store.preview(request)
                        deposit = request
                    }
                },enabled = !busy) { Text("Save to account without starting today") }
        }
        if (left == 0L || choice.isNotBlank()) {
            Text("Fund today", style = MaterialTheme.typography.titleMedium)
            Choice("New cash", selected = source == null) { source = null }
            BalancePicker(pos, source, { source = it }, false)
            Input("Add to daily cash (₱)", cash, { cash = it }, true)
            if (total != null) Line("Available today", money(total))
            if (source != null && (fresh ?: 0) > (pos.accounts[source]?.balance ?: 0L)) Text("Insufficient account balance.")
            Primary("Start budget", !busy && valid && (cash.isNotBlank() || (carry ?: 0) > 0)) {
                val funds = if (source != null && fresh!! > 0L) mapOf(source!! to fresh) else emptyMap()
                val command = home.setup(model.clock.instant(), ZoneId.systemDefault(),
                    if (source == null) fresh!! else 0L, funds, destination, save!!)
                model.submit(command, dismiss)
            }
            if (cash.isBlank() && carry == 0L) Text("Enter 0 to start a zero budget.")
        }
    }
    deposit?.let { request ->
        Panel("Save only", { deposit = null }) {
            val claims = request.add.map { it.action as Claim }
            Line("Destination", pos.label(claims.first().destination))
            claims.forEach { Line("From " + it.fromDay,money(it.cents)) }
            Line("Left to assign",money(left - claims.map { it.cents }.total()))
            Text("Today’s budget will stay unopened. Assign any remaining money when you start it.")
            Primary("Confirm savings", !busy) { model.submit(request, dismiss) }
            TextButton({ deposit = null }) { Text("Keep editing") }
        }
    }
}

@Composable
fun AdjustPanel(model: GastaModel, home: Dashboard, add: Boolean, busy: Boolean, dismiss: () -> Unit, transfer: () -> Unit) {
    var value by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val cents = value.cents()
    Panel(if (add) "Add to budget" else "Decrease budget", dismiss) {
        if (add && home.position.accounts.any { !it.value.archived }) Choice("From account", onClick = transfer)
        Input(if (add) "New cash (₱)" else "Take out (₱)", value, { value = it }, true)
        Input("Reason (optional)", note, { note = it })
        val after = cents?.let { runCatching { Math.addExact(home.position.available, if (add) it else -it) }.getOrNull() }
        if (after != null) Line(if (after >= 0) "Available after" else "Short by", money(kotlin.math.abs(after)))
        Primary(if (add) "Add new cash" else "Decrease", !busy && after != null && after >= 0 && cents > 0) {
            val change = External(CASH, cents!!, if (add) FlowKind.Increase else FlowKind.Decrease)
            model.submit(home.command(add = listOf(model.entry(change, note))), dismiss)
        }
    }
}

@Composable
fun ReservePanel(model: GastaModel, home: Dashboard, busy: Boolean, dismiss: () -> Unit) {
    var purpose by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var preset by rememberSaveable { mutableStateOf<String?>(null) }
    val pos = home.position
    val selection = pos.catalog.presets.find { it.id == preset }
    Panel("Set aside", dismiss) {
        Line("Available", money(pos.available))
        Choice("Custom purpose", selected = preset == null) { preset = null; purpose = "" }
        pos.catalog.presets.forEach { p ->
            Choice(p.name, money(p.cents), preset == p.id) {
                preset = p.id
                amount = p.cents.decimal()
                purpose = p.name
            }
        }
        if (preset == null) Input("Purpose", purpose, { purpose = it })
        Input("Amount (₱)", amount, { amount = it }, true)
        val cents = amount.cents() ?: 0
        if (selection != null) {
            Text("${cents / selection.cents} full uses · ${money(cents % selection.cents)} extra")
            TextButton({ runCatching { Math.addExact(cents, selection.cents) }.getOrNull()?.let { amount = it.decimal() } }) {
                Text("Add one more use")
            }
        }
        Primary("Set aside", !busy && cents in 1..pos.available && purpose.isNotBlank()) {
            model.submit(home.command(add = listOf(model.entry(Hold(purpose, cents, preset)))), dismiss)
        }
    }
}

@Composable
fun BudgetPanel(model: GastaModel, home: Dashboard, busy: Boolean, dismiss: () -> Unit, reserve: () -> Unit, cancel: () -> Unit, setup: () -> Unit) {
    val pos = home.position
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var amount by rememberSaveable { mutableStateOf("") }
    Panel("Budget options", dismiss) {
        if (!home.active) {
            Choice(if (pos.pending.isEmpty()) "Set today’s budget" else "Review leftover", onClick = setup)
            return@Panel
        }
        Line("Daily cash", money(pos.cash))
        Line("Set aside", money(pos.reserved))
        Line("Available", money(pos.available))
        pos.reserves.filterValues { !it.released }.forEach { (id, r) ->
            Choice(r.purpose, money(r.cents), id == selected) {
                selected = if (id == selected) null else id
                amount = ""
            }
            if (selected == id) {
                val preset = pos.catalog.presets.find { it.id == r.preset }
                if (preset != null) Text("${r.cents / preset.cents} full uses · ${money(r.cents % preset.cents)} extra")
                else if (r.preset != null) Text("The preset was deleted. Your money stays set aside until you release it or the budget day ends.")
                fun apply(action: Action) = model.submit(home.command(add = listOf(model.entry(action))), dismiss)
                Input("Amount (₱)", amount, { amount = it }, true)
                val cents = amount.cents() ?: 0
                Row {
                    TextButton({ apply(Refill(id, cents)) }, enabled = !busy && cents in 1..pos.available) { Text("Refill") }
                    TextButton({ apply(Release(id, cents.takeUnless { it == r.cents })) }, enabled = !busy && cents in 1..r.cents) { Text("Release") }
                    TextButton({ apply(Release(id)) }, enabled = !busy) { Text("Release all") }
                }
                if (r.preset == null) Primary("Spend from reserve", !busy && cents in 1..r.cents) {
                    apply(Purchase(cents, reserve = id, reservedCents = cents))
                }
            }
        }
        Primary("Set aside", pos.available > 0, reserve)
        TextButton(cancel) { Text("Cancel today’s budget", color = MaterialTheme.colorScheme.error) }
    }
}

suspend fun LedgerStore.all(period: Period): List<Posted> = buildList {
    do {
        val page = read(period, 250, size)
        addAll(page)
    } while (page.size == 250)
}

@Composable
fun CancelPanel(model: GastaModel, home: Dashboard, busy: Boolean, dismiss: () -> Unit, transfer: (Funds) -> Unit) {
    var rows by remember { mutableStateOf<List<Posted>>(emptyList()) }
    var command by remember { mutableStateOf<Command?>(null) }
    var result by remember { mutableStateOf<Position?>(null) }
    var reason by remember { mutableStateOf<String?>(null) }
    var short by remember { mutableStateOf<String?>(null) }
    var keeping by remember { mutableStateOf<List<Posted>>(emptyList()) }
    LaunchedEffect(home.cursor.revision,home.today) {
        short = null
        result = null
        command = null
        reason = null
        try {
            val today = model.store.all(Period(home.today, home.today))
            rows = budgetEntries(today, home.today)
            val affected = rows.mapTo(mutableSetOf()) { it.entry.id }
            keeping = today.filter { it.entry.id !in affected }
            require(rows.any { it.entry.action is Start }) { "This budget is no longer active." }
            val newDebts = home.position.debts.filterValues { it.origin in affected }.keys
            val linked = today.firstOrNull { row ->
                when (val action = row.entry.action) {
                    is Repay, is CloseDebt -> action.references().any { it in newDebts }
                    is Refund -> action.receipt in affected
                    else -> false
                }
            }
            require(linked == null) {
                "Review the linked ${requireNotNull(linked).title(home.position)} in History first. It cannot be reversed automatically."
            }
            val request = home.command(remove = rows.map { it.entry.id }, reason = "Cancel budget")
            result = model.store.preview(request).cursor.position.on(home.today)
            command = request
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) {
            short = (e as? AccountShortfall)?.accountId
            reason = if (e is IllegalArgumentException) e.message else "Could not verify all affected balances."
        }
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    val opening = rows.firstOrNull { it.entry.action is Start }?.entry
    if (editing && opening != null) {
        OpeningEditor(home,model,opening,busy,{ editing = false },dismiss)
        return
    }
    Panel("Cancel today’s budget?", dismiss) {
        if (opening != null) Choice("Edit starting budget","Correct the opening and keep later activity") { editing = true }
        Text("This reverses the listed records in Gasta. Keep real purchases and transfers recorded. Independent account activity stays.")
        rows.forEach { row ->
            val amount = row.effect.changes[CASH] ?: row.effect.spending
            if (amount == 0L) Text(row.title(home.position)) else Line(row.title(home.position),money(amount))
        }
        if (keeping.isNotEmpty()) {
            var show by remember { mutableStateOf(false) }
            TextButton({ show = !show }) { Text("Unaffected activity · " + keeping.size) }
            if (show) keeping.forEach { row -> Text(row.title(home.position)) }
        }
        result?.let { after ->
            after.accounts.forEach { (id, a) ->
                val original = home.position.accounts[id]?.balance
                if (original != null && original != a.balance) Line(a.name, "${money(original)} → ${money(a.balance)}")
            }
            Line("Left to reassign", money(after.pending.values.total()))
            home.position.debts.filterKeys { it !in after.debts }.values.forEach { debt ->
                Line("Remove loan · " + debt.person, money(debt.due))
            }
            home.position.bills.forEach { (id,bill) ->
                if (bill.paid != after.bills[id]?.paid) Text("Reopen bill · " + bill.name)
            }
        }
        reason?.let {
            Text(it, color = MaterialTheme.colorScheme.error)
            rows.mapNotNull { row -> row.entry.action as? Move }.filter {
                CASH in it.sources && it.destination == short && home.position.accounts[it.destination]?.archived == false
            }.distinctBy { it.destination }.forEach { movement ->
                Choice("Record return transfer", home.position.label(movement.destination) + " → Daily cash") {
                    transfer(Funds(movement.destination, CASH))
                }
            }
        }
        if (command != null) Primary("Confirm cancellation", !busy) { model.submit(command!!, dismiss) }
        TextButton(dismiss) { Text("Close") }
    }
}
