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

import java.time.LocalDate

@Composable
fun InstallmentPanel(id: String, home: Dashboard, model: GastaModel, close: () -> Unit) {
    val loan = home.position.debts.getValue(id)
    var first by rememberSaveable { mutableStateOf(loan.plan?.first ?: bankDate(model.clock.millis()).toString()) }
    var count by rememberSaveable { mutableStateOf(loan.plan?.count?.toString() ?: "1") }
    var weekly by rememberSaveable { mutableStateOf(loan.plan?.weekly ?: false) }
    fun save(plan: Installments?) {
        model.submit(home.command(add = listOf(model.entry(LoanDates(id,plan)))),close)
    }
    Panel("Repayment schedule",close) {
        Line("Remaining principal", money(loan.due))
        Input("First due date · YYYY-MM-DD",first,{ first = it })
        Input("Number of payments",count,{ count = it },true)
        Row {
            FilterChip(!weekly,{ weekly = false },{ Text("Monthly") })
            FilterChip(weekly,{ weekly = true },{ Text("Weekly") })
        }
        val plan = Installments(first,count.toIntOrNull() ?: 0,loan.due,weekly)
        val dates = runCatching { plan.dates(loan.due) }.getOrNull()
        if (dates == null) Text("Enter a valid date and between 1 and 120 payments.")
        else {
            dates.forEach { Line(it.date.toString(),money(it.planned)) }
            Text("This schedules the remaining principal. No payment is posted.")
            Primary("Save schedule") { save(plan) }
        }
        if (loan.plan != null) TextButton({ save(null) }) { Text("Remove schedule") }
    }
}

@Composable
fun CombinePanel(id: String, home: Dashboard, model: GastaModel, close: () -> Unit) {
    val debt = home.position.debts.getValue(id)
    var selected by remember { mutableStateOf(setOf(id)) }
    val candidates = home.position.debts.filterValues {
        it.bundle == null && it.due > 0 && it.direction == debt.direction &&
            it.person.trim().equals(debt.person.trim(), true)
    }
    Panel("Combine loans",close) {
        Text("Only combine loans for the same person. Each keeps its original receipt and repayment history.")
        candidates.entries.forEachIndexed { n, (key,item) ->
            Choice(item.person + " · " + (n + 1), money(item.due) + " of " + money(item.principal), key in selected) {
                if (key != id) selected = if (key in selected) selected-key else selected+key
            }
        }
        if (candidates.size == 1) Text("No other compatible open loans.")
        Primary("Combine selected", selected.size > 1) {
            model.submit(home.command(add = listOf(model.entry(BundleLoans(selected.toList())))),close)
        }
    }
}

@Composable
fun LoanBundlePanel(id: String, home: Dashboard, model: GastaModel, close: () -> Unit, select: (String) -> Unit) {
    val components = home.position.loanComponents(id)
    val debt = components.getValue(id)
    val due = components.values.map { it.due }.total()
    val incoming = debt.direction == Direction.OwedToMe
    var amount by rememberSaveable { mutableStateOf(due.decimal()) }
    var fee by rememberSaveable { mutableStateOf("") }
    var account by rememberSaveable { mutableStateOf<String?>(null) }
    var link by rememberSaveable { mutableStateOf<String?>(null) }
    var option by rememberSaveable { mutableStateOf("Balance") }
    fun save(a: Action) = model.submit(home.command(add = listOf(model.entry(a))),close)
    Panel(debt.person,close) {
        Line(if (incoming) "Owed to me" else "I owe",money(due))
        val cents = amount.cents() ?: 0L
        val interest = if (fee.isBlank()) 0L else fee.cents()
        val full = interest?.let { runCatching { Math.addExact(cents,it) }.getOrNull() }
        val parts = if (cents in 1..due) components.principalParts(cents) else emptyMap()
        Text("Original loans",style = MaterialTheme.typography.titleMedium)
        components.entries.forEachIndexed { n, (key,item) ->
            Choice("Loan ${n+1} · " + money(item.due), "This payment · " + money(parts[key] ?: 0L)) { select(key) }
        }
        if (due > 0) {
            Text("Principal applies to the oldest outstanding loan first. Open a loan above to pay it separately.")
            Input("Principal (₱)",amount,{ amount = it; link = null },true)
            Input("Interest (₱)",fee,{ fee = it; link = null },true)
            listOf("Balance","Link existing","Record only").forEach { label ->
                Choice(label,selected = option == label) { option = label; link = null; account = null }
            }
            if (option == "Balance") BalancePicker(home.position,account,{ account = it })
            if (option == "Link existing" && full != null) MovementPicker(home,model,if (incoming) full else -full,link) { link = it }
            val valid = option == "Record only" || account != null || link != null
            Primary("Record combined payment", valid && parts.isNotEmpty() && full != null) {
                save(Repay(id,cents,interest!!,account,link,parts))
            }
        }
        TextButton({ save(BundleLoans(components.keys.toList(),separate = true)) }) { Text("Separate loans") }
    }
}
