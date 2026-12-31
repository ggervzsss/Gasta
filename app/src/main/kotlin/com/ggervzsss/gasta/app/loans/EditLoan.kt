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
    val original = loan?.terms
    var type by rememberSaveable { mutableStateOf(loan?.kind ?: LoanType.Record) }
    var interest by rememberSaveable { mutableStateOf(original?.interest?.decimal().orEmpty()) }
    var fees by rememberSaveable { mutableStateOf(original?.fees?.decimal().orEmpty()) }
    var category by rememberSaveable { mutableStateOf(original?.category) }
    val down = original?.down ?: 0L
    val terms = if (!direct || !borrowed) original else {
        val proposed = if (type == LoanType.Record) LoanTerms(type) else LoanTerms(type,
            interest.optionalMoney() ?: -1, fees.optionalMoney() ?: -1,
            category.takeIf { type == LoanType.Purchase }, down)
        proposed.takeUnless { original == null && it == LoanTerms(loan.kind) }
    }
    val source = account.takeIf { type == LoanType.Cash || down > 0 }
    val reclassify = terms != original
    var quote by remember { mutableStateOf<Pair<Command, Commit>?>(null) }
    val name = person.trim().takeIf { !member && it != debt.person }
    val note = purpose.trim().takeIf { !group && it != item.description }
    val moneyChanged = direct && (amount != debt.principal || source != loan.account || reclassify)
    val renameGroup = group && title.trim() != originalTitle
    val changed = renameGroup || name != null || note != null || moneyChanged || time != entry.at
    val problem = if (amount <= 0) "Enter a positive amount." else item.principalProblem(amount)
        ?: if (direct && runCatching {
            terms?.validate(loan.copy(account = source, cents = amount))
        }.isFailure) "Check the charges against the total repayment." else null
    val step = quote?.let { (command, result) ->
        PanelStep("Review classification", { quote = null }) {
            Line("Type", type.label)
            Line("Outstanding", money(result.cursor.position.debts.getValue(item.id).due))
            val paid = item.activity.map { it.entry.id }.toSet() + entry.id
            val revised = result.changed.filter { it.entry.id in paid }.associateBy { it.entry.id }
            val delta = (item.activity + item.origin).sumOf { old ->
                (revised[old.entry.id]?.effect?.spending ?: old.effect.spending) - old.effect.spending
            }
            Line("Change in spending", money(delta))
            listOfNotNull(loan?.account, source).distinct().forEach { id ->
                Line(home.position.label(id), money(home.position.balance(id)) + " → " +
                    money(result.cursor.position.balance(id)))
            }
            Text("Past payments are recalculated on their original dates. Review existing expenses for duplicates.")
            Primary("Confirm classification", !busy && home.cursor.revision == revision) {
                model.submit(command, close)
            }
            TextButton({ quote = null }) { Text("Keep editing") }
        }
    } ?: PanelStep(if (group) "Edit group" else "Edit loan") {
        ProtectSheetChanges(changed || interest != original?.interest?.decimal().orEmpty() ||
            fees != original?.fees?.decimal().orEmpty() || category != original?.category)
        if (home.cursor.revision != revision) {
            Text("Balances changed. Reopen the editor to review this loan.")
            return@PanelStep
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
                if (borrowed && down == 0L) {
                    Text("Loan type", style = MaterialTheme.typography.labelLarge)
                    OptionStrip(listOf("Cash", "Purchase", "Record only"), type.ordinal) { type = LoanType.entries[it] }
                }
                if (type == LoanType.Purchase) LoanCategory(home.position, category) { category = it }
                GastaField(if (type == LoanType.Record || !borrowed) "Amount (₱)" else "Total including charges (₱)",
                    raw, { raw = it }, decimal = true, problem = problem)
                if (borrowed && type != LoanType.Record) {
                    Input("Included interest (₱)", interest, { interest = it }, true)
                    Input("Included fees (₱)", fees, { fees = it }, true)
                }
                if (type == LoanType.Cash || down > 0 || !borrowed) {
                    BalanceField(if (borrowed && down == 0L) "Received in" else "Paid from", home.position, account,
                        { account = it; if (!borrowed) type = if (it == null) LoanType.Record else LoanType.Cash },
                        includeCash = true, nullOption = if (down > 0L) null else "Already recorded outside this loan")
                }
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
        Primary(if (reclassify) "Review changes" else "Save changes", !busy && changed && person.isNotBlank() && problem == null) {
            val label = note.takeUnless { direct }
            val ids = scope.map { it.id }
            val additions = buildList {
                if (name != null || label != null) add(model.entry(LabelLoans(ids, name, label)))
                if (renameGroup) add(model.entry(home.position.loanGroupChange(debt.bundle, ids, title)))
            }
            val edits = if (direct) item.correctedEntries(amount, source, time, note ?: entry.note, terms) else emptyList()
            val command = home.command(add = additions, replace = edits, reason = "Edit loan details")
            if (reclassify) model.launchChecked { quote = command to model.store.preview(command) }
            else model.submit(command, close)
        }
    }
    step.Show(close)
}
