package com.ggervzsss.gasta.app.loans

import com.ggervzsss.gasta.app.design.displayDate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

internal fun LoanHistory.compatibleWith(other: LoanHistory) =
    debt.bundle == null && debt.due > 0 && debt.direction == other.debt.direction &&
        debt.person.trim().equals(other.debt.person.trim(), ignoreCase = true)

@Composable
internal fun GroupLoans(
    current: LoanHistory, all: Collection<LoanHistory>, home: Dashboard,
    model: GastaModel, busy: Boolean, close: () -> Unit, saved: () -> Unit,
) {
    val separate = current.debt.bundle != null
    val candidates = all.filter {
        if (separate) it.debt.bundle == current.debt.bundle else it.compatibleWith(current)
    }
    val selected = rememberSaveable(saver = stringMapSaver) {
        mutableStateMapOf(current.id to current.id)
    }
    val ordered = candidates.filter { separate || it.id in selected }
    var review by rememberSaveable { mutableStateOf(false) }
    val title = if (separate) "Separate loans" else if (review) "Confirm same person" else "Combine loans"
    Panel(title, { if (review) review = false else close() }) {
        Text(if (separate) "Each loan will appear separately. Previous payments keep their original allocation."
            else if (review) "Confirm that these loans belong to the same ${current.debt.person}. Combined payments apply in this order."
            else "Names can match by coincidence. Choose only loans belonging to the same person.")
        val items = if (review) ordered else candidates
        items.forEachIndexed { index, item ->
            val label = item.loanLabel() + " · " + item.origin.entry.day.displayDate()
            if (review || separate) Line("${index + 1}. $label", money(item.debt.due))
            else Choice(label, money(item.debt.due) + " left · #${item.origin.sequence}", item.id in selected) {
                if (item.id != current.id && selected.remove(item.id) == null) selected[item.id] = item.id
            }
        }
        if (ordered.size > 1) MoneyTotal("Outstanding", ordered.map { it.debt.due }.total())
        if (review || separate) {
            Text("Each loan keeps its receipts. You can also pay an individual loan.")
            Primary(if (separate) "Separate loans" else "Confirm and combine", !busy && ordered.size > 1) {
                val action = BundleLoans(ordered.map { it.id }, separate)
                model.submit(home.command(add = listOf(model.entry(action))), saved)
            }
        } else Primary("Review order", ordered.size >= 2) { review = true }
    }
}
