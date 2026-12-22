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

import com.ggervzsss.gasta.app.entry.Plan
import com.ggervzsss.gasta.app.entry.PlanPanel
import com.ggervzsss.gasta.app.home.title
import java.time.LocalDate

@Composable
fun BillsScreen(home: Dashboard, model: GastaModel, busy: Boolean, back: () -> Unit, details: (String) -> Unit) {
    val bills = home.position.bills
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val today = LocalDate.now(model.clock.withZone(ZoneId.of("Asia/Manila"))).toString()
    fun save(a: Action, note: String = "") {
        model.submit(home.command(add = listOf(model.entry(a, note)))) { editing = null; selected = null }
    }
    Page("Bills", back, { TextButton({ editing = "" }) { Text("New") } }) {
        if (bills.isEmpty()) Choice("Add your first bill", "One-time or monthly") { editing = "" }
        for (bill in bills.values.sortedWith(compareBy({ !it.active }, { it.due }))) {
            val due = when {
                bill.archived -> "Archived"
                !bill.active -> "Paid"
                bill.due < today -> "Overdue · " + bill.due
                else -> "Due " + bill.due
            }
            Choice(bill.name, due + " · " + (bill.cents?.let(::money) ?: "Amount unknown")) { selected = bill.id }
        }
    }
    if (editing != null) {
        val bill = bills[editing]
        var name by rememberSaveable { mutableStateOf(bill?.name.orEmpty()) }
        var cents by rememberSaveable { mutableStateOf(bill?.cents?.decimal().orEmpty()) }
        var due by rememberSaveable { mutableStateOf(bill?.due ?: today) }
        var monthly by rememberSaveable { mutableStateOf(bill?.monthly == true) }
        var note by rememberSaveable { mutableStateOf(bill?.note.orEmpty()) }
        Panel(if (bill == null) "New bill" else "Edit bill", { editing = null }) {
            Input("Bill name", name, { name = it })
            Input("Due date · YYYY-MM-DD", due, { due = it })
            Input("Amount (₱) · optional", cents, { cents = it }, true)
            Input("Note", note, { note = it })
            FilterChip(monthly, { monthly = !monthly }, { Text(if (monthly) "Repeats monthly" else "Repeat monthly") })
            Primary("Save bill", !busy && name.isNotBlank() && (cents.isBlank() || cents.cents() != null)) {
                val action = bill?.edit() ?: ChangeBill(name, due)
                save(action.copy(name = name, cents = cents.cents(), monthly = monthly, due = due, note = note))
            }
        }
    } else bills[selected]?.let { bill ->
        var choose by rememberSaveable { mutableStateOf(false) }
        var plan by rememberSaveable(bill.cycle, bill.cents, stateSaver = com.ggervzsss.gasta.app.entry.planSaver) { mutableStateOf(Plan()) }
        val cents = bill.cents
        if (choose && cents != null) PlanPanel(home.position, cents, plan, { choose = false }) { plan = it; choose = false }
        else Panel(bill.name, { selected = null }) {
            Line(if (bill.monthly) "Monthly" else "One time", bill.due)
            if (bill.note.isNotBlank()) Text(bill.note)
            if (bill.active && cents != null) {
                val purchase = plan.purchase(cents, bill.category)
                Choice("Pay from", purchase.sources.keys.joinToString(" + ") { home.position.label(it) }) { choose = true }
                Primary("Record payment · " + money(cents), !busy) { save(purchase.copy(billCycle = bill.cycle), bill.name) }
            }
            Choice("Edit bill") { editing = bill.id }
            Choice(if (bill.archived) "Restore bill" else "Archive bill") { save(bill.edit().copy(archived = !bill.archived)) }
            bill.paid.asReversed().forEach { cycle ->
                Choice("Paid " + cycle.paidOn, "Due ${cycle.due} · ${money(cycle.cents)}") { selected = null; details(cycle.receipt) }
            }
        }
    }
}
