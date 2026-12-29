package com.ggervzsss.gasta.app.loans

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun OffsetSheet(
    scope: List<LoanHistory>, matches: List<LoanHistory>, home: Dashboard, model: GastaModel,
    busy: Boolean, close: () -> Unit, receipt: (String) -> Unit,
) {
    val person = scope.first().debt.person
    val outgoing = scope.first().debt.direction == Direction.IOwe
    val targets = (if (outgoing) scope else matches).filter { it.debt.due > 0 }
    val credits = (if (outgoing) matches else scope).filter { it.debt.due > 0 }
    val revision by rememberSaveable { mutableLongStateOf(home.cursor.revision) }
    var targetId by rememberSaveable { mutableStateOf(targets.singleOrNull()?.id) }
    val selected = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String, String>() }
    var reviewing by rememberSaveable { mutableStateOf(false) }
    var raw by rememberSaveable { mutableStateOf<String?>(null) }
    val target = targets.find { it.id == targetId }
    val chosen = credits.filter { it.id in selected }
    val available = chosen.outstanding()
    val limit = minOf(available, target?.debt?.due ?: 0L)
    val amount = raw?.let { it.cents() ?: 0L } ?: limit
    val valid = amount in 1..limit && target != null
    val portions = if (valid) chosen.associate { it.id to it.debt }.principalParts(amount) else emptyMap()
    val cancel = { if (reviewing) reviewing = false else close() }
    Panel(if (reviewing) "Review offset" else "Offset balance", close, scrollKey = reviewing, stepBack = cancel.takeIf { reviewing }) {
        ProtectSheetChanges(!reviewing && (targetId != targets.singleOrNull()?.id || selected.isNotEmpty() || raw != null))
        if (revision != home.cursor.revision) {
            Text("Balances changed. Reopen the offset to review them.")
            return@Panel
        }
        if (reviewing && valid) {
            val payments = mapOf(target.id to amount)
            val split = home.position.allocation(payments)
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Illustration(R.drawable.art_offset, size = 80.dp)
                Text(money(amount), style = MaterialTheme.typography.headlineLarge, color = LocalGastaColors.current.amount)
                Text("Offset with $person")
            }
            Text("Balance changes", style = MaterialTheme.typography.titleMedium)
            Line("You owe · ${target.loanLabel()}", changeLabel(target.debt.due, amount))
            chosen.forEach { credit ->
                portions[credit.id]?.let { Line("$person owes you · ${credit.loanLabel()}", changeLabel(credit.debt.due, it)) }
            }
            if (target.debt.bundle != null) {
                val group = home.position.loanComponents(target.id).values.map { it.due }.total()
                MoneyTotal("Group balance", group - amount)
            }
            Text("In Analytics", style = MaterialTheme.typography.titleMedium)
            Line("Money in / out", money(0))
            SettlementLines(home.position, split)
            MoneyTotal("Personal spending", split.spending)
            Primary("Confirm offset", !busy) {
                val row = model.entry(offsetPayment(payments, portions))
                model.submit(home.command(add = listOf(row))) { close(); receipt(row.id) }
            }
        } else {
            Text("Use what $person owes you to reduce a loan with $person.")
            Text("$person owes you", style = MaterialTheme.typography.titleMedium)
            credits.forEach { credit ->
                val checked = credit.id in selected
                Choice(credit.loanLabel(), "${credit.origin.entry.day.displayDate()} · ${money(credit.debt.due)}",
                    checked, leading = { Checkbox(checked, null) }) {
                    if (checked) selected.remove(credit.id) else selected[credit.id] = "yes"
                    raw = null
                }
            }
            MoneyTotal("Selected", available)
            Text("Apply to", style = MaterialTheme.typography.titleMedium)
            targets.forEach { loan ->
                Choice(loan.loanLabel(), "${loan.subtitle} · ${money(loan.debt.due)}", target == loan,
                    leading = { Illustration(loan.art) }) { targetId = loan.id; raw = null }
            }
            if (limit > 0) {
                GastaField("Offset amount (₱)", raw ?: limit.decimal(), { raw = it }, decimal = true,
                    problem = if (valid) null else "Enter up to ${money(limit)}.")
                Line("Loan remaining", if (valid) money(target.debt.due - amount) else "—")
                Line("Still to collect", if (valid) money(available - amount) else "—")
            }
            Text("Both balances decrease. No money moves. Partial offsets use the first selected rows in list order.")
            Primary("Review offset", valid && !busy) { reviewing = true }
        }
    }
}

private fun changeLabel(before: Long, applied: Long) = money(before) + " → " + money(before - applied)
