package com.ggervzsss.gasta.app.loans

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

internal fun LoanHistory.compatibleWith(other: LoanHistory) =
    id != other.id && debt.bundle == null && debt.due > 0 && debt.direction == other.debt.direction &&
        debt.person.trim().equals(other.debt.person.trim(), ignoreCase = true)

@Composable
internal fun GroupLoans(
    scope: List<LoanHistory>, all: Collection<LoanHistory>, separate: Boolean, home: Dashboard,
    model: GastaModel, busy: Boolean, close: () -> Unit, saved: () -> Unit,
) {
    val current = scope.first()
    val extending = !separate && scope.size > 1
    val members = scope.mapTo(mutableSetOf()) { it.id }
    val candidates = all.filter { it.compatibleWith(current) }
    val selected = rememberSaveable(saver = stringMapSaver) { mutableStateMapOf<String, String>() }
    // Use the same chronological order as the repayment preview, even for a backdated addition.
    val ordered = all.filter { it.id in members || (!separate && it.id in selected && it.compatibleWith(current)) }
    var review by rememberSaveable { mutableStateOf(false) }
    val title = when {
        separate -> "Separate loans"
        review -> "Confirm same person"
        extending -> "Add to group"
        else -> "Combine loans"
    }
    Panel(title, { if (review) review = false else close() }) {
        Text(when {
            separate -> "Each loan will appear separately. Previous payments keep their original allocation."
            review -> "Confirm these loans belong to the same ${current.debt.person}. Future payments apply in this order."
            candidates.isEmpty() -> "No other open loans match this name and direction."
            extending -> "Choose open loans for ${current.debt.person}. Previous payments stay where they are."
            else -> "Names can match by coincidence. Choose only loans belonging to the same person."
        })
        if (review || separate) {
            ordered.forEachIndexed { index, item ->
                Line("${index + 1}. ${item.groupLabel()}", if (item.debt.due == 0L) "Settled" else money(item.debt.due))
            }
        } else {
            if (extending) Line("${scope.size} loans in group", money(scope.map { it.debt.due }.total()))
            else Line(current.groupLabel(), money(current.debt.due))
            candidates.forEach { item ->
                Choice(item.groupLabel(), money(item.debt.due) + " left · #${item.origin.sequence}", item.id in selected) {
                    if (selected.remove(item.id) == null) selected[item.id] = item.id
                }
            }
        }
        val ready = separate || ordered.size > members.size
        if (ready) MoneyTotal("Outstanding", ordered.map { it.debt.due }.total())
        if (review || separate) {
            Text("Each loan keeps its receipts. You can also pay an individual loan.")
            val label = if (separate) "Separate loans" else if (extending) "Confirm and add" else "Confirm and combine"
            Primary(label, !busy && ready) {
                val action = BundleLoans(ordered.map { it.id }, separate)
                model.submit(home.command(add = listOf(model.entry(action))), saved)
            }
        } else if (candidates.isNotEmpty()) Primary("Review order", ready) { review = true }
    }
}

private fun LoanHistory.groupLabel() = loanLabel() + " · " + origin.entry.day.displayDate()
