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
