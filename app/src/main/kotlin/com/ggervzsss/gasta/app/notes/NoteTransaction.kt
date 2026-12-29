package com.ggervzsss.gasta.app.notes

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.*
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.entry.*
import com.ggervzsss.gasta.app.presets.CategoryPicker
import com.ggervzsss.gasta.app.shared.*
import com.ggervzsss.gasta.ledger.*

private enum class Field { Payment, Category, Credit }

@Composable
internal fun NoteTransaction(
    id: String, incoming: Boolean, items: List<NoteItem>, home: Dashboard, model: GastaModel,
    busy: Boolean, close: () -> Unit, done: () -> Unit,
) {
    val pos = home.position
    val catalog = pos.catalog
    var field by rememberSaveable { mutableStateOf<Field?>(null) }
    var raw by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var at by rememberSaveable { mutableStateOf<Long?>(null) }
    val initialCategory = catalog.category(pos.sheets[id]?.category)?.takeUnless { it.archived }?.id
    var category by rememberSaveable { mutableStateOf(initialCategory) }
    var plan by rememberSaveable(stateSaver = planSaver) { mutableStateOf(Plan(null)) }
    var credit by rememberSaveable { mutableStateOf("") }
    val amount = raw.cents() ?: 0L
    val payment = plan.payment(amount, category)
    val available = remember(items, at) {
        items.availableAt(at ?: Long.MAX_VALUE)
    }
    val used = if (incoming || !plan.selected || credit.isEmpty()) 0L else credit.cents() ?: -1L
    val limit = minOf(amount, available)
    val cancel = { field = null }
    when (field) {
        Field.Category -> CategoryPicker(catalog, emptyList(), category, { category = it; cancel() }, cancel)
        Field.Payment -> PersonalPayment(pos, amount, plan, "Note only", cancel, incoming) {
            plan = it
            if (!it.selected) credit = ""
            cancel()
        }
        Field.Credit -> Panel("Use contributions", cancel) {
            var value by rememberSaveable { mutableStateOf(credit) }
            ProtectSheetChanges(value != credit)
            Line("Available", money(available))
            Text("Pay the full amount from your selected balance. Only the part you cover counts as spending.")
            Input("Covered amount (₱)", value, { value = it }, true)
            TextButton({ value = limit.decimal() }) { Text("Use " + money(limit)) }
            TextButton({ credit = ""; cancel() }) { Text("Use none") }
            Primary("Apply amount", (value.cents() ?: -1L) in 0L..limit) { credit = value; cancel() }
        }
        null -> Panel(if (incoming) "Receive contribution" else "Record expense", close) {
            ProtectSheetChanges(raw.isNotEmpty() || name.isNotEmpty() || text.isNotEmpty() || at != null ||
                category != initialCategory || plan != Plan(null) || credit.isNotEmpty())
            Input("Amount (₱)", raw, { raw = it }, true)
            if (incoming) Input("Received from", name, { name = it })
            else DetailField("Category", catalog.category(category)?.name ?: "General") { field = Field.Category }
            DetailField(if (incoming) "Received in" else "Payment",
                if (plan.selected) plan.sourceLabel(pos, payment) else "Note only",
                pos.accounts[plan.singleId()]) { field = Field.Payment }
            if (!incoming && plan.selected && (available > 0 || credit.isNotEmpty())) {
                DetailField("Use contributions", if (used > 0) money(used) else "None") { field = Field.Credit }
            }
            Input("Note (optional)", text, { text = it })
            PaymentTime(if (incoming) "Received on" else "Date and time", at, model.clock) { at = it }
            if (!plan.selected) Text("Only this note changes.", style = MaterialTheme.typography.bodySmall)
            else if (amount > 0) {
                if (payment == null) Text("Review your payment split.", color = MaterialTheme.colorScheme.error)
                else BalancePreview(pos, payment.sources, incoming)
                if (used !in 0L..limit) Text("Use up to " + money(limit) + " in contributions.", color = MaterialTheme.colorScheme.error)
                else MoneyTotal(if (incoming) "Income" else "My spending", if (incoming) 0L else amount - used)
            }
            val totals = remember(items) { items.noteTotals() }
            val fits = amount <= Long.MAX_VALUE - (if (incoming) totals.received else totals.spent)
            if (!fits) Text("This amount would exceed the note limit.", color = MaterialTheme.colorScheme.error)
            val valid = fits && amount > 0 && (!plan.selected || payment != null) && used in 0L..limit && (!incoming || name.isNotBlank())
            Primary(if (!plan.selected) "Save to note" else if (incoming) "Save contribution" else "Save expense", valid && !busy) {
                val time = at ?: model.clock.millis()
                val person = name.trim().takeIf { incoming }
                val transaction = payment?.let {
                    val source = plan.singleId()
                    val action = if (incoming) External(requireNotNull(source), amount,
                        if (source == CASH) FlowKind.Increase else FlowKind.Deposit, person)
                    else it.copy(noteCredit = used)
                    model.entry(action, text, time)
                }
                val item = NoteItem(id, amount, person, category.takeUnless { incoming }, transaction?.id, used, time)
                model.submit(home.noteCommand(model.entry(item, text), transaction), done)
            }
        }
    }
}

@Composable
internal fun ReviewNoteLink(
    id: String, receipt: String, totals: NoteTotals, home: Dashboard, model: GastaModel,
    busy: Boolean, back: () -> Unit, done: () -> Unit,
) {
    var row by remember(receipt, home.cursor.revision) { mutableStateOf<Posted?>(null) }
    LedgerRead(receipt, home.cursor.revision) { row = model.store.detail(receipt) }
    Panel("Review link", back) {
        val posted = row ?: return@Panel LoadingStatus("Reading transaction")
        val entry = posted.entry
        val deposit = entry.action as? External
        val purchase = entry.action as? Purchase
        val amount = deposit?.cents ?: requireNotNull(purchase).cents
        var name by rememberSaveable { mutableStateOf(deposit?.contributor.orEmpty()) }
        ProtectSheetChanges(name != deposit?.contributor.orEmpty())
        MoneyHero(posted.activityArt(home.position), posted.activityTitle(home.position, null), amount)
        Text(timeLabel(entry.at))
        if (entry.note.isNotBlank()) Text(entry.note)
        if (deposit != null && deposit.contributor == null) Input("Received from", name, { name = it })
        posted.effect.changes.forEach { (key, value) -> Line(home.position.label(key), money(value)) }
        Line("Money note", home.position.sheets.getValue(id).displayName())
        val before = if (deposit != null) totals.received else totals.spent
        val after = runCatching { Math.addExact(before, amount) }.getOrNull()
        Line(if (deposit != null) "Received" else "Spent", money(before) + " → " + (after?.let(::money) ?: "Check amount"))
        Text("Already recorded in Gasta. Balances, income and spending stay the same.")
        Primary("Link transaction", !busy && after != null && (deposit == null || name.isNotBlank())) {
            val item = NoteItem(id, amount, name.trim().takeIf { deposit != null }, purchase?.category, entry.id, occurredAt = entry.at)
            model.submit(home.noteCommand(model.entry(item, entry.note), entry, link = true), done)
        }
    }
}
