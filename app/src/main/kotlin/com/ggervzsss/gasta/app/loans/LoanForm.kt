package com.ggervzsss.gasta.app.loans

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.presets.CategoryPicker
import com.ggervzsss.gasta.ledger.*

internal val LoanType.label get() = when (this) {
    LoanType.Cash -> "Cash loan"
    LoanType.Purchase -> "Financed purchase"
    LoanType.Record -> "Record only"
}

internal val LoanType.art get() = when (this) {
    LoanType.Cash -> R.drawable.art_money
    LoanType.Purchase -> R.drawable.art_bag
    LoanType.Record -> R.drawable.art_menu_money_notes
}

@Composable
internal fun LoanCategory(position: Position, category: String?, choose: (String?) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Choice("Category", position.catalog.category(category)?.name ?: "General") { open = true }
    if (open) CategoryPicker(position.catalog, emptyList(), category, {
        choose(it)
        open = false
    }, { open = false })
}

internal fun String.optionalMoney() = if (isBlank()) 0L else cents()

@Composable
internal fun LoanForm(
    home: Dashboard, model: GastaModel, busy: Boolean, direction: Direction, close: () -> Unit,
    saved: (String, Direction) -> Unit,
) {
    var kind by rememberSaveable { mutableStateOf(direction) }
    var type by rememberSaveable { mutableStateOf<LoanType?>(null) }
    val step = loanStep(home, model, busy, kind, { kind = it }, type, { type = it }, saved)
    step.Show(close)
}

@Composable
private fun loanStep(
    home: Dashboard, model: GastaModel, busy: Boolean, kind: Direction, direction: (Direction) -> Unit,
    selected: LoanType?, choose: (LoanType?) -> Unit, saved: (String, Direction) -> Unit,
): PanelStep {
    val borrowing = kind == Direction.IOwe
    if (selected == null) {
        return PanelStep("New loan", scrollKey = "type") {
            OptionStrip(listOf("I borrowed", "I lent"), if (borrowing) 0 else 1) {
                direction(if (it == 0) Direction.IOwe else Direction.OwedToMe)
            }
            Text("What are you tracking?", style = MaterialTheme.typography.titleMedium)
            ActionRow(LoanType.Cash.art, "Cash loan", if (borrowing)
                "I received money. Only interest and fees count as spending."
                else "I gave someone money to pay back.") { choose(LoanType.Cash) }
            if (borrowing) ActionRow(LoanType.Purchase.art, "Financed purchase",
                "I bought something to pay off over time. Count it as I pay.") { choose(LoanType.Purchase) }
            ActionRow(LoanType.Record.art, "Record only",
                "Track an existing balance without moving money.") { choose(LoanType.Record) }
        }
    }
    var person by rememberSaveable { mutableStateOf("") }
    var reason by rememberSaveable { mutableStateOf("") }
    var raw by rememberSaveable { mutableStateOf("") }
    var interest by rememberSaveable { mutableStateOf("") }
    var fees by rememberSaveable { mutableStateOf("") }
    var down by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var account by rememberSaveable { mutableStateOf<String?>(null) }
    var at by rememberSaveable { mutableStateOf<Long?>(null) }
    var due by rememberSaveable { mutableStateOf("") }
    var count by rememberSaveable { mutableStateOf("12") }
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var reviewing by rememberSaveable { mutableStateOf(false) }
    val purchase = selected == LoanType.Purchase
    val terms = LoanTerms(selected, interest.optionalMoney() ?: -1, fees.optionalMoney() ?: -1,
        category, down.optionalMoney() ?: -1)
    val source = account.takeIf { selected == LoanType.Cash || terms.down > 0 }
    val loan = runCatching {
        val total = Math.addExact(requireNotNull(raw.cents()) - terms.down, terms.charges)
        Loan(person.trim(), total, kind, source, terms).also { terms.validate(it) }
    }.getOrNull()
    val plan = remember(due, count, mode, loan) {
        if (due.isBlank() || loan == null) null else runCatching {
            val size = if (mode == 0) 1 else requireNotNull(count.toIntOrNull()).also { require(it in 2..120) }
            Installments(requireNotNull(due.calendarDay()).toString(), size, loan.cents, mode == 2)
                .withCharges(terms.charges).also { it.dates(it.total) }
        }.getOrNull()
    }
    val invalidDate = (mode != 0 || due.isNotBlank()) && plan == null
    if (reviewing && loan != null && !invalidDate) {
        return loanReviewStep(home.position, loan, plan, reason, busy, { reviewing = false }) { schedule ->
            val original = model.entry(loan, reason, at ?: model.clock.millis())
            val dates = schedule?.let { model.entry(LoanDates(original.id, it), at = original.at) }
            model.submit(home.command(add = listOfNotNull(original, dates))) { saved(original.id, kind) }
        }
    }
    return PanelStep("New loan", { choose(null) }, scrollKey = selected) {
        val dirty = person.isNotEmpty() || reason.isNotEmpty() || raw.isNotEmpty() || interest.isNotEmpty() ||
            fees.isNotEmpty() || down.isNotEmpty() || category != null || account != null || at != null ||
            due.isNotEmpty() || count != "12" || mode != 0
        ProtectSheetChanges(dirty)
        var changingType by remember { mutableStateOf(false) }
        ActionRow(selected.art, selected.label, "Change loan type") {
            if (dirty) changingType = true else choose(null)
        }
        if (changingType) DiscardChanges({ changingType = false }) { choose(null) }
        val prefs = com.ggervzsss.gasta.app.settings.LocalPreferences.current
        val history = formHistory(model, home, HistoryKind.LoanEntry, at,
            enabled = prefs.peopleSuggestions || prefs.transactionSuggestions)
        val names = remember(history, person, kind, prefs.peopleSuggestions) {
            if (prefs.peopleSuggestions && person.isNotBlank()) history?.loanNames(kind, person).orEmpty() else emptyList()
        }
        val purposes = remember(history, person, kind, reason, prefs.transactionSuggestions) {
            if (prefs.transactionSuggestions && reason.isNotBlank())
                history?.loanPurposes(kind, person, reason).orEmpty() else emptyList()
        }
        if (purchase) {
            Input("What did you buy?", reason, { reason = it })
            Suggestions("purpose", purposes) { reason = it }
        }
        Input(if (purchase) "Who paid for it?" else if (borrowing) "Borrowed from" else "Lent to", person, { person = it })
        Suggestions("name", names) { person = it }
        if (purchase) LoanCategory(home.position, category) { category = it }
        val problem = when {
            raw.isBlank() || loan != null -> null
            terms.down > 0 && source == null -> "Choose where you paid from."
            else -> "Check the amounts. Leave a positive balance."
        }
        GastaField(if (purchase) "Purchase price (₱)" else "Amount (₱)", raw, { raw = it },
            decimal = true, problem = problem)
        if (purchase) Input("Down payment (₱)", down, { down = it }, true)
        if (selected == LoanType.Cash || terms.down > 0) {
            BalanceField(if (borrowing && !purchase) "Received in" else "Paid from", home.position, account,
                { account = it }, includeCash = true)
        }
        if (borrowing && selected != LoanType.Record) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { Input("Total interest (₱)", interest, { interest = it }, true) }
                Box(Modifier.weight(1f)) { Input("Fees (₱)", fees, { fees = it }, true) }
            }
        }
        if (!purchase) {
            Input("What was it for? (optional)", reason, { reason = it })
            Suggestions("purpose", purposes) { reason = it }
        }
        PaymentTime("Loan date and time", at, model.clock) { at = it }
        Text("Repayment plan", style = MaterialTheme.typography.labelLarge)
        OptionStrip(listOf("Once", "Monthly", "Weekly"), mode) { mode = it }
        if (mode != 0) Input("Payments", count, { count = it }, true)
        CalendarField(if (mode == 0) "Due date (optional) · YYYY-MM-DD" else "First due date · YYYY-MM-DD",
            due, { due = it }, problem = if (invalidDate && loan != null) "Check the date and number of payments." else null)
        MoneyTotal(if (borrowing) "Total to repay" else "To collect", loan?.cents)
        Primary(if (mode == 0) "Review loan" else "Review installments", !busy && loan != null &&
            person.isNotBlank() && (selected != LoanType.Cash || account != null) && !invalidDate &&
            (!purchase || reason.isNotBlank())) { reviewing = true }
    }
}
