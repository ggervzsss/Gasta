package com.ggervzsss.gasta.app.receipts

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.entry.Part
import com.ggervzsss.gasta.app.entry.Plan
import com.ggervzsss.gasta.app.entry.PlanPanel
import com.ggervzsss.gasta.app.entry.Role
import com.ggervzsss.gasta.app.entry.sourceLabel
import com.ggervzsss.gasta.app.entry.PaidForSomeone
import com.ggervzsss.gasta.app.entry.recipientLabel
import com.ggervzsss.gasta.app.entry.recipientDetail
import com.ggervzsss.gasta.app.presets.CategoryPicker
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun Purchase.plan(): Plan {
    val first = sources.keys.firstOrNull()
    return Plan(first, sources.filterKeys { it != first }.mapValues { it.value.decimal() },
        borrowed.map { Part(Role.Borrow, it.person, it.cents.decimal(), it.id) } +
        advanced.map { Part(Role.Advance, it.person, it.cents.decimal(), it.id) } +
        treated.map { Part(Role.Treat, it.person, it.cents.decimal(), it.id) } +
        contributions.map { Part(Role.Contribution, it.person, it.cents.decimal(), it.id) } +
        treatsReceived.map { Part(Role.TreatReceived, it.person, it.cents.decimal(), it.id) },
        held = held?.let { if (it.cents == cents) it.copy(cents = 0) else it },
        fullAmount = sources.isEmpty() && treatsReceived.size == 1 && treatsReceived.single().cents == cents)
}

@Composable
internal fun PurchaseEditor(
    model: GastaModel, home: Dashboard, entry: Entry, purchase: Purchase, reservedBefore: Long, routine: Boolean, review: (Command) -> Unit,
) {
    val p = home.position
    var amount by rememberSaveable { mutableStateOf(purchase.cents.decimal()) }
    var note by rememberSaveable { mutableStateOf(entry.note) }
    val originalPlan = remember(purchase) { purchase.plan() }
    var plan by rememberSaveable(stateSaver = com.ggervzsss.gasta.app.entry.planSaver) { mutableStateOf(originalPlan) }
    var category by rememberSaveable { mutableStateOf(purchase.category) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var changeSource by rememberSaveable { mutableStateOf(false) }
    var changeTime by rememberSaveable { mutableStateOf(false) }
    var at by rememberSaveable { mutableLongStateOf(entry.at) }
    ProtectSheetChanges(amount != purchase.cents.decimal() || note != entry.note || category != purchase.category ||
        at != entry.at || plan != originalPlan)
    val changed = if (entry.at == at) entry else Entry(entry.action, at, ZoneId.systemDefault().id, entry.id, entry.note)
    Choice("Purchase time", LocalDateTime.parse(changed.localTime)
        .format(DateTimeFormatter.ofPattern("MMM d, uuuu · h:mm a")) + " · " + changed.zone) { changeTime = true }
    if (changeTime) TimePanel(at, model.clock.millis(), { changeTime = false }) {
        at = it
        changeTime = false
    }
    Input("Amount (₱)", amount, { amount = it }, true)
    Input("Note", note, { note = it })
    Choice("Category", p.catalog.category(category)?.name ?: "General") { choosing = true }
    if (choosing) CategoryPicker(p.catalog, emptyList(), category, { category = it; choosing = false }, { choosing = false })
    val cents = amount.cents() ?: 0
    Choice("Payment", plan.sourceLabel(p, null)) { changeSource = true }
    if (changeSource) PlanPanel(p.copy(cashDay = changed.day), cents, plan, { changeSource = false }, historical = true, store = model.store, before = changed.at, home = home) { plan = it; changeSource = false }
    var sharing by rememberSaveable { mutableStateOf(false) }
    Choice("Paid for someone", listOfNotNull(plan.recipientLabel, plan.recipientDetail).joinToString(" · ")) { sharing = true }
    if (sharing) PaidForSomeone(plan, cents, model.store, { sharing = false }, changed.at, home = home) { plan = it; sharing = false }
    val direct = routine && changed.day == home.today && runCatching {
        plan.purchase(cents, category).isSimpleExpense()
    }.getOrDefault(false)
    Primary(if (direct) "Save changes" else "Review changes", cents > 0) {
        model.launchChecked {
            val adjusted = plan.purchase(cents, category)
            val revised = purchase.reviseReserve(adjusted, reservedBefore).copy(
                categorySnapshot = if (category == purchase.category) purchase.categorySnapshot else p.catalog.category(category))
            review(home.command(replace = listOf(changed.copy(action = revised, note = note.trim())), reason = "Edit expense"))
        }
    }
}
