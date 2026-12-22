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

@Composable
fun LoansScreen(home: Dashboard, model: GastaModel, busy: Boolean, back: () -> Unit, details: (String) -> Unit) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val position = home.position
    val loans = position.debts
    var bundle by rememberSaveable { mutableStateOf<String?>(null) }
    var panel by rememberSaveable { mutableStateOf("") }
    Page("Loans", back, { TextButton({ creating = true }) { Text("New") } }) {
        if (loans.isEmpty()) Choice("Record a loan", "Track money you borrow or lend") { creating = true }
        for (direction in Direction.entries) {
            val group = loans.filterValues { it.direction == direction }
            if (group.isEmpty()) continue
            val title = if (direction == Direction.IOwe) "I owe" else "Owed to me"
            Line(title, money(group.values.map { it.due }.total()))
            group.entries.distinctBy { it.value.bundle ?: it.key }.sortedBy {
                position.loanComponents(it.key).values.all { debt -> debt.due == 0L }
            }.forEach { (id, debt) ->
                val parts = position.loanComponents(id)
                val cents = parts.values.map { it.due }.total()
                val title = debt.person + if (parts.size > 1) " · ${parts.size} loans" else ""
                Choice(title, if (cents == 0L) "Settled" else money(cents) + " remaining") {
                    if (parts.size > 1) bundle = id else selected = id
                }
            }
        }
    }
    bundle?.let { key ->
        LoanBundlePanel(key,home,model,{ bundle = null }) { bundle = null; selected = it }
    }
    if (creating) {
        var person by rememberSaveable { mutableStateOf("") }
        var amount by rememberSaveable { mutableStateOf("") }
        var borrowing by rememberSaveable { mutableStateOf(true) }
        var account by rememberSaveable { mutableStateOf<String?>(null) }
        Panel("New loan", { creating = false }) {
            Row {
                FilterChip(borrowing, { borrowing = true }, { Text("I borrowed") })
                FilterChip(!borrowing, { borrowing = false }, { Text("I lent") })
            }
            Input("Name", person, { person = it })
            Input("Amount (₱)", amount, { amount = it }, true)
            Text(if (borrowing) "Received in" else "Paid from")
            Choice("Record only", selected = account == null) { account = null }
            BalancePicker(position, account, { account = it })
            val cents = amount.cents() ?: 0L
            Primary("Record loan", !busy && person.isNotBlank() && cents > 0) {
                val loan = Loan(person.trim(), cents, if (borrowing) Direction.IOwe else Direction.OwedToMe, account)
                model.submit(home.command(add = listOf(model.entry(loan)))) { creating = false }
            }
        }
    }
    val id = selected ?: return
    val debt = loans[id] ?: return
    if (panel == "Schedule") {
        InstallmentPanel(id,home,model) { panel = "" }
        return
    }
    if (panel == "Combine") {
        CombinePanel(id,home,model) { panel = ""; selected = null }
        return
    }
    var amount by rememberSaveable { mutableStateOf(debt.due.decimal()) }
    var interest by rememberSaveable { mutableStateOf("") }
    var method by rememberSaveable { mutableStateOf("Balance") }
    var account by rememberSaveable { mutableStateOf<String?>(null) }
    var link by rememberSaveable { mutableStateOf<String?>(null) }
    var records by remember { mutableStateOf<List<Posted>>(emptyList()) }
    var closing by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val incoming = debt.direction == Direction.OwedToMe
    LedgerRead(home.cursor.revision, id) {
        records = (model.store.dependents(id) + model.store.dependents(debt.origin))
            .distinctBy { it.entry.id }.sortedByDescending { it.sequence }
    }
    var paidAt by rememberSaveable { mutableStateOf<Long?>(null) }
    var chooseTime by rememberSaveable { mutableStateOf(false) }
    fun save(action: Action) {
        val time = if (action is Repay) paidAt else null
        model.submit(home.command(add = listOf(model.entry(action, at = time ?: model.clock.millis())))) { selected = null }
    }
    if (chooseTime) com.ggervzsss.gasta.app.entry.TimePanel(paidAt ?: model.clock.millis(),model.clock.millis(),{ chooseTime = false }, title = "Payment time") {
        paidAt = it
        chooseTime = false
    }
    Panel(debt.person, { selected = null }) {
        Line(if (incoming) "Owed to me" else "I owe", money(debt.due))
        Choice("Original receipt", money(debt.principal)) { selected = null; details(debt.origin) }
        if (debt.due > 0) {
            debt.plan?.dates(debt.due)?.filter { it.remaining > 0 }?.take(3)?.forEach {
                Line("Due " + it.date, money(it.remaining))
            }
            Choice(if (debt.plan == null) "Set a schedule" else "Change schedule") { panel = "Schedule" }
            if (debt.bundle == null) TextButton({ panel = "Combine" }) { Text("Combine with another loan") }
            Choice("Repayment time", paidAt?.let { java.time.Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())
                .format(java.time.format.DateTimeFormatter.ofPattern("MMM d, uuuu · h:mm a")) } ?: "Now") { chooseTime = true }
            if (paidAt != null) TextButton({ paidAt = null }) { Text("Use current time") }
            Input("Principal (₱)", amount, { amount = it; link = null }, true)
            Input("Interest (₱) · optional", interest, { interest = it; link = null }, true)
            val principal = amount.cents() ?: 0
            val fee = if (interest.isBlank()) 0L else interest.cents()
            val value = fee?.let { runCatching { Math.addExact(principal, it) }.getOrNull() }
            Text(if (incoming) "Received in" else "Paid from")
            listOf("Balance", "Link existing", "Record only").forEach { option ->
                Choice(option, selected = option == method) { method = option }
            }
            if (method == "Balance") BalancePicker(position, account, { account = it })
            if (method == "Link existing" && value != null) {
                MovementPicker(home, model, if (incoming) value else -value, link) { link = it }
            }
            val valid = method == "Record only" || (method == "Balance" && account != null) || (method == "Link existing" && link != null)
            Primary("Record repayment", !busy && valid && principal in 1..debt.due && value != null) {
                save(Repay(id, principal, fee!!, account.takeIf { method == "Balance" }, link.takeIf { method == "Link existing" }))
            }
            if (incoming) {
                TextButton({ closing = true }) { Text("Forgive as a gift") }
                TextButton({ closing = false }) { Text("Write off as a loss") }
                closing?.let { gift ->
                    Text(if (gift) "Adds the remaining amount to Gifts without moving cash." else "Records a loss outside personal spending.")
                    Primary("Close " + money(debt.due), !busy) { save(CloseDebt(id, debt.due, gift)) }
                }
            }
        }
        records.filter { row -> (row.entry.action is Repay || row.entry.action is CloseDebt) && id in row.entry.action.references() || (row.entry.action as? Refund)?.others?.containsKey(id) == true }.forEach { row ->
            Choice(row.title(position), row.entry.day) { selected = null; details(row.entry.id) }
        }
    }
}

@Composable
fun MovementPicker(home: Dashboard, model: GastaModel, amount: Long, selected: String?, choose: (String) -> Unit) {
    var rows by remember(amount, home.cursor.revision) { mutableStateOf<List<Posted>>(emptyList()) }
    var offset by remember(amount, home.cursor.revision) { mutableIntStateOf(0) }
    var more by remember(amount, home.cursor.revision) { mutableStateOf(false) }
    LedgerRead(amount, home.cursor.revision, offset) {
        val page = model.store.matchingMovement(amount, offset)
        more = page.size == 50
        rows = rows + page
    }
    if (rows.isEmpty()) Text("No matching movement")
    rows.forEach { row ->
        Choice(row.title(home.position), row.entry.day + " · " + money(amount), selected == row.entry.id) { choose(row.entry.id) }
    }
    if (more && offset < rows.size) TextButton({ offset = rows.size }) { Text("Earlier matches") }
}
