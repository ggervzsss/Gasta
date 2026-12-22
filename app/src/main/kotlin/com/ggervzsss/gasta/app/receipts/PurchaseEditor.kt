package com.ggervzsss.gasta.app.receipts

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId
import com.ggervzsss.gasta.app.entry.Plan
import com.ggervzsss.gasta.app.entry.PlanPanel
import com.ggervzsss.gasta.app.entry.Part
import com.ggervzsss.gasta.app.entry.Role
import com.ggervzsss.gasta.app.presets.CategoryPicker

private fun Purchase.plan(): Plan {
    val first = sources.keys.firstOrNull()
    return Plan(first, sources.filterKeys { it != first }.mapValues { it.value.decimal() },
        borrowed.map { Part(Role.Borrow, it.person, it.cents.decimal(), it.id) } +
        advanced.map { Part(Role.Advance, it.person, it.cents.decimal(), it.id) } +
        contributions.map { Part(Role.Contribution, it.person, it.cents.decimal(), it.id) })
}

@Composable
internal fun PurchaseEditor(
    model: GastaModel, home: Dashboard, entry: Entry, purchase: Purchase, review: (Command) -> Unit,
) {
    val p = home.position
    var amount by rememberSaveable { mutableStateOf(purchase.cents.decimal()) }
    var note by rememberSaveable { mutableStateOf(entry.note) }
    var plan by rememberSaveable(stateSaver = com.ggervzsss.gasta.app.entry.planSaver) { mutableStateOf(purchase.plan()) }
    var category by rememberSaveable { mutableStateOf(purchase.category) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var changeSource by rememberSaveable { mutableStateOf(false) }
    var changeTime by rememberSaveable { mutableStateOf(false) }
    var at by rememberSaveable { mutableLongStateOf(entry.at) }
    val changed = if (entry.at == at) entry else Entry(entry.action, at, ZoneId.systemDefault().id, entry.id, entry.note)
    Choice("Purchase time", changed.localTime.replace('T', ' ') + " · " + changed.zone) { changeTime = true }
    if (changeTime) com.ggervzsss.gasta.app.entry.TimePanel(at, model.clock.millis(), { changeTime = false }) {
        at = it
        changeTime = false
    }
    Input("Amount (₱)", amount, { amount = it }, true)
    Input("Note", note, { note = it })
    Choice("Category", p.catalog.category(category)?.name ?: "General") { choosing = true }
    if (choosing) CategoryPicker(p.catalog, emptyList(), category, { category = it; choosing = false }, { choosing = false })
    val cents = amount.cents() ?: 0
    Choice("Pay from", plan.primary?.let { p.label(it) } ?: "Other") { changeSource = true }
    if (changeSource) PlanPanel(p.copy(cashDay = changed.day), cents, plan, { changeSource = false }, historical = true) { plan = it; changeSource = false }
    Primary("Review changes", cents > 0) {
        model.launchChecked {
            val adjusted = plan.purchase(cents, category)
            val reserved = minOf(purchase.reservedCents, adjusted.sources[CASH] ?: 0)
            val revised = adjusted.copy(billCycle = purchase.billCycle, preset = purchase.preset,
                reserve = purchase.reserve.takeIf { reserved > 0 }, reservedCents = reserved,
                supplementConfirmed = purchase.supplementConfirmed,
                categorySnapshot = if (category == purchase.category) purchase.categorySnapshot else p.catalog.category(category))
            review(home.command(replace = listOf(changed.copy(action = revised, note = note.trim())), reason = "Edit expense"))
        }
    }
}
