package com.ggervzsss.gasta.app.payments

import com.ggervzsss.gasta.app.accounts.orderedAccounts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.entry.*
import com.ggervzsss.gasta.app.loans.*
import com.ggervzsss.gasta.app.presets.CategoryPicker
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate

@Composable
internal fun billEditorStep(
    bill: Bill?, initial: LocalDate, home: Dashboard, model: GastaModel, busy: Boolean,
    back: (() -> Unit)?, saved: (LocalDate) -> Unit,
): PanelStep {
    var name by rememberSaveable { mutableStateOf(bill?.name.orEmpty()) }
    var amount by rememberSaveable { mutableStateOf(bill?.cents?.decimal().orEmpty()) }
    var day by rememberSaveable { mutableStateOf(bill?.due ?: initial.toString()) }
    var repeat by rememberSaveable { mutableStateOf(bill?.monthly ?: true) }
    val initialCategory = if (bill == null) home.position.catalog.category("bills")?.takeUnless { it.archived }?.id else bill.category
    var category by rememberSaveable { mutableStateOf(initialCategory) }
    var note by rememberSaveable { mutableStateOf(bill?.note.orEmpty()) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val due = day.calendarDay()
    val valid = amount.isBlank() || (amount.cents() ?: 0) > 0
    val step = PanelStep(if (bill == null) "New bill" else "Edit bill", back) {
        ProtectSheetChanges(name != bill?.name.orEmpty() || amount != bill?.cents?.decimal().orEmpty() ||
            day != (bill?.due ?: initial.toString()) || repeat != (bill?.monthly ?: true) ||
            category != initialCategory || note != bill?.note.orEmpty())
        Input("Bill name", name, { name = it })
        GastaField("Amount (₱) · optional", amount, { amount = it }, decimal = true,
            problem = if (valid) null else "Enter a positive amount.")
        Text("Leave blank if the amount varies.", style = MaterialTheme.typography.bodySmall)
        CalendarField("Due date · YYYY-MM-DD", day, { day = it }, problem = if (due == null) "Choose a valid date." else null)
        if (bill?.paid.isNullOrEmpty()) OptionStrip(listOf("Once", "Monthly"), if (repeat) 1 else 0) { repeat = it == 1 }
        else Line("Repeat", if (repeat) "Monthly" else "Once")
        Choice("Category", home.position.catalog.category(category)?.name ?: "General") { choosing = true }
        Input("Note (optional)", note, { note = it })
        if (bill == null) Text("Scheduling a bill doesn’t deduct money.", style = MaterialTheme.typography.bodySmall)
        Primary("Save bill", !busy && name.isNotBlank() && due != null && valid) {
            val amountDue = amount.cents()
            val keepAmount = bill?.takeIf { repeat && it.due == day && it.cents == amountDue }?.cycleAmount
            val change = (bill?.edit() ?: ChangeBill(name, day)).copy(name = name.trim(), due = day, cents = amountDue,
                monthly = repeat, category = category, note = note.trim(), cycleAmount = keepAmount)
            model.submit(home.command(add = listOf(model.entry(change)))) { saved(requireNotNull(due)) }
        }
    }
    if (choosing) CategoryPicker(home.position.catalog, emptyList(), category,
        { category = it; choosing = false }, { choosing = false })
    return step
}

@Composable
internal fun billAmountStep(
    bill: Bill, home: Dashboard, model: GastaModel, busy: Boolean, close: () -> Unit, updated: () -> Unit,
): PanelStep {
    var raw by rememberSaveable { mutableStateOf(bill.amountDue?.decimal().orEmpty()) }
    val amount = raw.cents()
    return PanelStep("Set bill amount", close) {
        ProtectSheetChanges(raw != bill.amountDue?.decimal().orEmpty())
        Line(bill.name, LocalDate.parse(bill.due).format(fullDate))
        Input("Amount due (₱)", raw, { raw = it }, true)
        if (bill.monthly) Text("This change applies to this due date only. Future bills keep their usual amount.")
        Primary("Save amount", !busy && amount != null && amount > 0) {
            val action = if (bill.monthly) bill.edit().copy(cycleAmount = amount) else bill.edit().copy(cents = amount)
            model.submit(home.command(add = listOf(model.entry(action))), updated)
        }
    }
}

@Composable
internal fun billPaymentStep(
    bill: Bill, home: Dashboard, model: GastaModel, busy: Boolean,
    close: () -> Unit, saved: (String) -> Unit,
): PanelStep {
    val amount = requireNotNull(bill.amountDue)
    val accounts = home.position.orderedAccounts()
    val initialPlan = Plan(if (home.active) CASH else accounts.entries.firstOrNull { !it.value.archived }?.key)
    var plan by rememberSaveable(stateSaver = planSaver) { mutableStateOf(initialPlan) }
    var at by rememberSaveable { mutableStateOf<Long?>(null) }
    var reference by rememberSaveable { mutableStateOf("") }
    var split by rememberSaveable { mutableStateOf(false) }
    var expected by rememberSaveable { mutableLongStateOf(home.cursor.revision) }
    var changingAmount by rememberSaveable { mutableStateOf(false) }
    if (changingAmount) {
        return billAmountStep(bill, home, model, busy, { changingAmount = false }) {
            // Only accept the revision produced by our own amount change.
            expected = Math.incrementExact(home.cursor.revision)
            changingAmount = false
        }
    }
    val payment = remember(plan, amount, bill) { runCatching { plan.purchase(amount, bill.category) }.getOrNull() }
    var sharing by rememberSaveable { mutableStateOf(false) }
    return PanelStep("Record payment", close) {
        if (sharing) PaidForSomeone(plan, amount, model.store, { sharing = false }, home = home) { plan = it; sharing = false }
        else if (split) PlanPanel(home.position, amount, plan, { split = false }, store = model.store, home = home) {
            plan = it
            split = false
        }
        ProtectSheetChanges(plan != initialPlan || at != null || reference.isNotEmpty())
        Line(bill.name, "Due " + LocalDate.parse(bill.due).format(fullDate))
        MoneyTotal("Bill amount", amount)
        TextButton({ changingAmount = true }, enabled = !busy && expected == home.cursor.revision) {
            Text("Change this amount")
        }
        Choice("Payment", plan.sourceLabel(home.position, payment)) { split = true }
        Choice("Paid for someone", listOfNotNull(plan.recipientLabel, plan.recipientDetail).joinToString(" · ")) { sharing = true }
        if (payment != null) {
            payment.held?.let { Line("Held · " + home.position.funds[it.fund]?.title, money(it.cents)) }
            payment.sources.forEach { (id, cents) -> Line(home.position.label(id), money(cents)) }
            if (payment.personal != amount) Line("Your share", money(payment.personal))
        }
        PaymentTime("Payment date and time", at, model.clock) { at = it }
        Input("Reference (optional)", reference, { reference = it })
        Text("Record a payment you’ve already made.", style = MaterialTheme.typography.bodySmall)
        if (payment == null) Text("Review payment sources and shares for this amount.")
        if (expected != home.cursor.revision) Primary("Review updated bill", !busy, guardedExit(close))
        else Primary("Save payment", !busy && payment != null) {
            val purchase = requireNotNull(payment).copy(billCycle = bill.cycle)
            val note = listOf(bill.name, reference.trim()).filter { it.isNotBlank() }.joinToString(" · ")
            val row = model.entry(purchase, note, at ?: model.clock.millis())
            model.submit(home.command(add = listOf(row))) { saved(row.id) }
        }
    }
}
