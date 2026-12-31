package com.ggervzsss.gasta.app.loans

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun ScheduleForm(
    history: LoanHistory, home: Dashboard, model: GastaModel, busy: Boolean, close: () -> Unit,
) {
    val debt = history.debt
    val open = history.schedule.filterNot { it.paid }
    val initialFirst = rememberSaveable { (history.next?.due?.date ?: bankDate(model.clock.millis())).toString() }
    var first by rememberSaveable { mutableStateOf(initialFirst) }
    var count by rememberSaveable { mutableStateOf(open.size.coerceAtLeast(2).toString()) }
    var installments by rememberSaveable { mutableStateOf(open.size > 1) }
    var weekly by rememberSaveable { mutableStateOf(debt.plan?.weekly == true) }
    val size = if (installments) count.toIntOrNull() ?: 0 else 1
    val sameDates = history.next?.due?.date?.toString() == first && size == open.size &&
        (!installments || debt.plan?.weekly == weekly)
    val previous = open.map { it.due.remaining }
    val anchor = if (sameDates && installments && !weekly) {
        open.maxOf { it.due.date.dayOfMonth }.takeIf { it > open.first().due.date.dayOfMonth }
    } else null
    val equal = Installments(first, size, debt.due, weekly && installments, preferredDay = anchor)
    val preview = remember(equal, debt) {
        runCatching { equal.withCharges(debt.chargesLeft).dates(debt.due) }.getOrNull()
    }
    val originalCosts = remember(debt, size, preview) {
        if (debt.chargesLeft == 0L || preview == null) null
        else if (size != open.size) installmentColumn(debt.chargesLeft, size)
        else {
            var applied = 0L
            var charges = 0L
            previous.map { value ->
                applied += value
                val newTotal = debt.chargesFor(applied)
                (newTotal - charges).also { charges = newTotal }
            }
        }
    }
    var costs by rememberSaveable(history.id, debt.due, size) { mutableStateOf<LongArray?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    // Changing the first date or frequency must not discard customized amounts.
    var edits by rememberSaveable(history.id, debt.due, size) { mutableStateOf<LongArray?>(null) }
    val amounts = edits?.toList() ?: previous.takeIf { it.size == size } ?: preview.orEmpty().map { it.planned }
    // Paid dates are absent from the editor. Renumber only the remaining locks.
    val previousLocks = if (installments && size == open.size) {
        open.mapIndexedNotNull { index, payment ->
            (index + 1).takeIf { payment.number in debt.plan?.locked.orEmpty() }
        }
    } else emptyList()
    var locks by rememberSaveable(history.id, debt.due, size) { mutableStateOf(previousLocks.toIntArray()) }
    val plan = equal.copy(
        amounts = amounts.takeUnless { originalCosts == null && it == preview?.map { row -> row.planned } },
        charges = costs?.toList() ?: originalCosts,
        locked = locks.toList(),
    )
    val unchanged = sameDates && amounts == previous && plan.locked == previousLocks && plan.charges == originalCosts
    fun submit(next: Installments?) {
        model.submit(home.command(add = listOf(model.entry(LoanDates(history.id, next)))), close)
    }
    var removing by rememberSaveable { mutableStateOf(false) }
    val dirty = first != initialFirst || count != open.size.coerceAtLeast(2).toString() ||
        installments != (open.size > 1) || weekly != (debt.plan?.weekly == true) ||
        (edits != null || costs != null || plan.locked != previousLocks) && !unchanged
    val step = if (removing && debt.plan != null) {
        val back = { removing = false }
        PanelStep("Remove schedule?", back) {
            Text("Upcoming due dates will disappear from Payments. Recorded payments and the loan balance stay the same.")
            Line("Still outstanding", money(debt.due))
            Primary("Remove schedule", !busy) { submit(null) }
            TextButton(back) { Text("Cancel") }
        }
    } else PanelStep("Repayment schedule", action = if (debt.plan == null) null else ({
        SheetOptions("Schedule options", !busy && !dirty,
            SheetOption("Remove schedule", destructive = true) { removing = true })
    })) {
        ProtectSheetChanges(dirty)
        Line("Still outstanding", money(debt.due))
        OptionStrip(listOf("Once", "Multiple payments"), if (installments) 1 else 0) { installments = it == 1 }
        CalendarField(if (installments) "First due date · YYYY-MM-DD" else "Due date · YYYY-MM-DD", first, { first = it })
        if (installments) {
            Input("Payments", count, { count = it }, true)
            OptionStrip(listOf("Monthly", "Weekly"), if (weekly) 1 else 0) { weekly = it == 1 }
        }
        val valid = preview != null && (!installments || plan.count >= 2)
        if (!valid) Text("Enter a valid date and up to 120 payments of at least ₱0.01 each.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            if (installments) TextButton({ editing = true }, Modifier.fillMaxWidth()) { Text("Adjust amounts") }
            preview.orEmpty().forEachIndexed { i, due ->
                Line(due.date.format(fullDate), money(amounts[i]))
                plan.charges?.let { ChargeLine(amounts[i], it[i]) }
            }
            Text("Saving dates doesn’t move money.", style = MaterialTheme.typography.bodySmall)
        }
        Primary("Save schedule", !busy && valid) { if (unchanged) close() else submit(plan) }
    }
    step.Show(close)
    if (editing && installments && preview != null && size >= 2) {
        PlanEditor(preview, plan, { editing = false }) { adjusted, charges, locked ->
            costs = charges?.toLongArray()
            edits = adjusted.toLongArray()
            locks = locked.toIntArray()
            editing = false
        }
    }
}
