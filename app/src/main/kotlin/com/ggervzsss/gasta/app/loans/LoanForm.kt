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
internal fun LoanForm(
    home: Dashboard, model: GastaModel, busy: Boolean, direction: Direction, close: () -> Unit,
    saved: (String, Direction) -> Unit,
) {
    var kind by rememberSaveable { mutableStateOf(direction) }
    var person by rememberSaveable { mutableStateOf("") }
    var reason by rememberSaveable { mutableStateOf("") }
    var raw by rememberSaveable { mutableStateOf("") }
    var account by rememberSaveable { mutableStateOf<String?>(null) }
    var at by rememberSaveable { mutableStateOf<Long?>(null) }
    var due by rememberSaveable { mutableStateOf("") }
    val borrowing = kind == Direction.IOwe
    val cents = raw.cents()
    val date = due.calendarDay()
    val invalid = due.isNotEmpty() && date == null
    Panel("New loan", close) {
        OptionStrip(listOf("I borrowed", "I lent"), if (borrowing) 0 else 1) {
            kind = if (it == 0) Direction.IOwe else Direction.OwedToMe
        }
        GastaField(if (borrowing) "Borrowed from" else "Lent to", person, { person = it })
        GastaField("Amount (₱)", raw, { raw = it }, decimal = true)
        GastaField("What was it for? (optional)", reason, { reason = it })
        BalanceField(if (borrowing) "Received in" else "Paid from", home.position, account,
            { account = it }, includeCash = true, nullOption = "Record only")
        PaymentTime("Loan date and time", at, model.clock) { at = it }
        CalendarField("Due date (optional) · YYYY-MM-DD", due, { due = it },
            problem = if (invalid) "Enter a valid date." else null)
        Primary("Save loan", !busy && !invalid && person.isNotBlank() && cents != null && cents > 0) {
            val loan = Loan(person.trim(), requireNotNull(cents), kind, account)
            val original = model.entry(loan, reason, at ?: model.clock.millis())
            val dates = date?.let { LoanDates(original.id, Installments(it.toString(), 1, loan.cents)) }
            val entries = listOfNotNull(original, dates?.let { model.entry(it, at = original.at) })
            model.submit(home.command(add = entries)) { saved(original.id, kind) }
        }
    }
}

@Composable
internal fun ScheduleForm(
    history: LoanHistory, home: Dashboard, model: GastaModel, busy: Boolean, close: () -> Unit,
) {
    val debt = history.debt
    val open = history.schedule.filterNot { it.paid }
    var first by rememberSaveable { mutableStateOf((history.next?.due?.date ?: bankDate(model.clock.millis())).toString()) }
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
    val preview = remember(equal) { runCatching { equal.dates(debt.due) }.getOrNull() }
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
        amounts = amounts.takeUnless { it == preview?.map { row -> row.planned } },
        locked = locks.toList(),
    )
    val unchanged = sameDates && amounts == previous && plan.locked == previousLocks
    fun submit(next: Installments?) {
        model.submit(home.command(add = listOf(model.entry(LoanDates(history.id, next)))), close)
    }
    Panel("Repayment schedule", close) {
        Line("Still outstanding", money(debt.due))
        OptionStrip(listOf("Once", "Installments"), if (installments) 1 else 0) { installments = it == 1 }
        CalendarField(if (installments) "First due date · YYYY-MM-DD" else "Due date · YYYY-MM-DD", first, { first = it })
        if (installments) {
            Input("Payments", count, { count = it }, true)
            OptionStrip(listOf("Monthly", "Weekly"), if (weekly) 1 else 0) { weekly = it == 1 }
        }
        val valid = preview != null && (!installments || plan.count >= 2)
        if (!valid) Text("Enter a valid date and up to 120 payments of at least ₱0.01 each.",
            color = MaterialTheme.colorScheme.error)
        else {
            if (installments) TextButton({ editing = true }, Modifier.fillMaxWidth()) { Text("Adjust amounts") }
            preview.orEmpty().forEachIndexed { i, due -> Line(due.date.format(fullDate), money(amounts[i])) }
            Text("Saving dates doesn’t move money.", style = MaterialTheme.typography.bodySmall)
        }
        Primary("Save schedule", !busy && valid) { if (unchanged) close() else submit(plan) }
        if (debt.plan != null) TextButton({ submit(null) }, Modifier.fillMaxWidth(), enabled = !busy) {
            Text("Remove schedule", color = MaterialTheme.colorScheme.error)
        }
    }
    if (editing && installments && preview != null && size >= 2) {
        InstallmentEditor(preview, amounts, plan, { editing = false }) { adjusted, locked ->
            edits = adjusted.toLongArray()
            locks = locked.toIntArray()
            editing = false
        }
    }
}
