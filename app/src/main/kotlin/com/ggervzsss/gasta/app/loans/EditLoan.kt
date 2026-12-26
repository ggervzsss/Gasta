package com.ggervzsss.gasta.app.loans

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun EditLoan(
    scope: List<LoanHistory>, home: Dashboard, model: GastaModel, busy: Boolean, close: () -> Unit,
) {
    val item = scope.first()
    val debt = item.debt
    val group = scope.size > 1
    val member = !group && debt.bundle != null
    val borrowed = debt.direction == Direction.IOwe
    val entry = item.origin.entry
    val loan = entry.action as? Loan
    val direct = !group && loan != null
    val revision by rememberSaveable { mutableLongStateOf(home.cursor.revision) }
    val originalTitle = home.position.loanGroupNames[debt.bundle].orEmpty()
    var title by rememberSaveable { mutableStateOf(originalTitle) }
    var person by rememberSaveable { mutableStateOf(debt.person) }
    var purpose by rememberSaveable { mutableStateOf(item.description) }
    var raw by rememberSaveable { mutableStateOf(debt.principal.decimal()) }
    var account by rememberSaveable { mutableStateOf(loan?.account) }
    var time by rememberSaveable { mutableLongStateOf(entry.at) }
    val amount = raw.cents() ?: 0L
    val name = person.trim().takeIf { !member && it != debt.person }
    val note = purpose.trim().takeIf { !group && it != item.description }
    val moneyChanged = direct && (amount != debt.principal || account != loan.account)
    val renameGroup = group && title.trim() != originalTitle
    val changed = renameGroup || name != null || note != null || moneyChanged || time != entry.at
    val problem = if (amount <= 0) "Enter a positive amount." else item.principalProblem(amount)
    Panel(if (group) "Edit group" else "Edit loan", close) {
        if (home.cursor.revision != revision) {
            Text("Balances changed. Reopen the editor to review this loan.")
            return@Panel
        }
        if (member) Text("To change the name for all loans, use Edit group.")
        else GastaField(if (borrowed) "Borrowed from" else "Lent to", person, { person = it })
        if (group) {
            Text("Changing the person updates all ${scope.size} loans.")
            GastaField("Group name (optional)", title, { title = it })
            MoneyTotal("Outstanding", scope.map { it.debt.due }.total())
        } else {
            GastaField("What was it for? (optional)", purpose, { purpose = it })
            if (direct) {
                GastaField("Amount (₱)", raw, { raw = it }, decimal = true, problem = problem)
                BalanceField(if (borrowed) "Received in" else "Paid from", home.position, account,
                    { account = it }, includeCash = true, nullOption = "Record only")
                PaymentTime("Loan date and time", time, model.clock) { time = it }
                if (moneyChanged && problem == null) {
                    if (account != null || loan.account != null) Text("This corrects the original account movement.")
                    if (amount != debt.principal && debt.plan != null) Text("Equal installments will be recalculated.")
                    MoneyTotal("New outstanding", amount - (debt.principal - debt.due))
                }
            } else {
                Line("Original amount", money(debt.principal))
                Text("The amount and date come from the original transaction. Only the loan label changes here.")
            }
        }
        Primary("Save changes", !busy && changed && person.isNotBlank() && problem == null) {
            val label = note.takeUnless { direct }
            val ids = scope.map { it.id }
            val additions = buildList {
                if (name != null || label != null) add(model.entry(LabelLoans(ids, name, label)))
                if (renameGroup) add(model.entry(home.position.loanGroupChange(debt.bundle, ids, title)))
            }
            val edits = if (direct) item.correctedEntries(amount, account, time, note ?: entry.note) else emptyList()
            model.submit(home.command(add = additions, replace = edits, reason = "Edit loan details"), close)
        }
    }
}
