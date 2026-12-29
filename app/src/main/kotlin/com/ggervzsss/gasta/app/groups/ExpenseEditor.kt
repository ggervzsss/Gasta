package com.ggervzsss.gasta.app.groups

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.activity.*
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.entry.*
import com.ggervzsss.gasta.app.presets.CategoryPicker
import com.ggervzsss.gasta.app.shared.*
import com.ggervzsss.gasta.ledger.*

private enum class Field { Payers, Shares, Payment, Category, History }

@Composable
internal fun ExpenseEditor(
    id: String, book: GroupBook, original: Entry?, home: Dashboard, model: GastaModel, busy: Boolean,
    close: () -> Unit, done: () -> Unit, initialReceipt: Entry? = null,
) {
    val old = original?.action as? GroupBuy
    val pos = home.position
    val catalog = pos.catalog
    val starting = initialReceipt?.action as? Purchase
    var receiptId by rememberSaveable { mutableStateOf(initialReceipt?.id) }
    var receipt by remember(receiptId, home.cursor.revision) { mutableStateOf(initialReceipt?.takeIf { it.id == receiptId }) }
    LedgerRead(receiptId, home.cursor.revision) {
        receiptId?.let { receipt = requireNotNull(model.store.detail(it)).entry }
    }
    val recorded = receipt?.action as? Purchase
    var label by rememberSaveable { mutableStateOf(old?.label?.ifBlank { original.note } ?: initialReceipt?.note.orEmpty()) }
    var note by rememberSaveable { mutableStateOf(if (old?.label.isNullOrBlank()) "" else original.note) }
    var raw by rememberSaveable { mutableStateOf((old?.cents ?: starting?.cents)?.decimal().orEmpty()) }
    var exact by rememberSaveable { mutableStateOf(old?.exact ?: false) }
    var at by rememberSaveable { mutableStateOf(original?.at) }
    var field by rememberSaveable { mutableStateOf<Field?>(null) }
    var changedSplit by rememberSaveable { mutableStateOf(false) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var plan by rememberSaveable(stateSaver = planSaver) { mutableStateOf(Plan(null)) }
    var track by rememberSaveable { mutableStateOf(false) }
    val originalPayers = remember(old, book) {
        old?.paidBy?.mapValues { it.value.decimal() } ?: mapOf((book.owner ?: book.members.first().id) to "")
    }
    val originalShares = remember(old, book) {
        if (old == null) book.members.associate { it.id to "" }
        else book.partsFor(original.id).mapValues { it.value.decimal() }
    }
    val payers = rememberSaveable(saver = stringMapSaver) {
        mutableStateMapOf<String, String>().apply { putAll(originalPayers) }
    }
    val amounts = rememberSaveable(saver = stringMapSaver) {
        mutableStateMapOf<String, String>().apply { putAll(originalShares) }
    }
    val cents = raw.cents() ?: 0L
    val legacy = old != null && old.parts.isEmpty() && !changedSplit
    val shares = when {
        legacy -> emptyMap()
        exact -> amounts.mapValues { it.value.cents() ?: 0L }
        else -> runCatching { book.definition.split(cents, amounts.keys) }.getOrDefault(emptyMap())
    }
    val payments = payers.mapValues { if (payers.size == 1) cents else it.value.cents() ?: 0L }
    fun balanced(parts: Map<String, Long>) = parts.values.all { it > 0 } &&
        runCatching { parts.values.total() }.getOrNull() == cents
    val valid = (legacy || balanced(shares)) && balanced(payments)
    val paid = payments[book.owner] ?: 0L
    val share = shares[book.owner] ?: 0L
    val linked = receiptId != null
    val payment = if (linked) recorded else if (paid > 0) plan.payment(paid, category)
        else if (track && share > 0) Purchase(share, emptyMap(), category = category) else null
    val match = if (linked) recorded != null && recorded.sources.values.total() == paid && (paid > 0 || share > 0)
        else paid == 0L || !plan.selected || payment != null
    val cancel = { field = null }
    when (field) {
        Field.Payers -> SplitForm(book, cents, payers.size > 1, payers.toMap(), cancel, payment = true) { _, values ->
            payers.clear()
            payers.putAll(values)
            cancel()
        }
        Field.Shares -> SplitForm(book, cents, exact, amounts.toMap(), cancel) { custom, values ->
            exact = custom
            amounts.clear()
            amounts.putAll(values)
            changedSplit = true
            cancel()
        }
        Field.Category -> CategoryPicker(catalog, emptyList(), category, { category = it; cancel() }, cancel)
        Field.Payment -> PersonalPayment(pos, paid, plan, "Group only", cancel, link = { field = Field.History }) {
            plan = it
            receiptId = null
            cancel()
        }
        Field.History -> LinkPicker(home, model, cancel, amount = paid) {
            receiptId = it.entry.id
            if (label.isBlank()) label = it.entry.note
            cancel()
        }
        null -> Panel(if (old == null) "Group expense" else "Edit expense", close) {
            ProtectSheetChanges(receiptId != initialReceipt?.id || category != null || plan != Plan(null) || track ||
                label != (old?.label?.ifBlank { original.note } ?: initialReceipt?.note.orEmpty()) ||
                note != (if (old?.label.isNullOrBlank()) "" else original.note) || at != original?.at ||
                raw != (old?.cents ?: starting?.cents)?.decimal().orEmpty() || exact != (old?.exact ?: false) ||
                payers.toMap() != originalPayers || amounts.splitChanged(originalShares, exact))
            Input("Total amount (₱)", raw, { raw = it }, true)
            Input("Description", label, { label = it })
            DetailField("Paid by", payments.keys.joinToString(" & ") { book.name(it) }) { field = Field.Payers }
            DetailField("Split between", if (legacy) "Original members · Equal" else
                "${amounts.size} people · " + if (exact) "Exact" else "Equal") { field = Field.Shares }
            if (cents > 0 && !valid) Text("Match payments and shares to the total.", color = MaterialTheme.colorScheme.error)
            if (valid && !legacy && book.owner != null) {
                if (old == null && (paid > 0 || linked)) {
                    DetailField("My payment", if (linked) "Linked transaction" else if (plan.selected)
                        plan.sourceLabel(pos, payment) else "Group only", pos.accounts[plan.singleId()].takeUnless { linked }) {
                        field = Field.Payment
                    }
                    if (paid != cents) Line("I paid", money(paid))
                } else if (old == null && share > 0) {
                    Choice("Track my share", "Include in spending without moving money", track) { track = !track }
                }
                if (linked && recorded != null) {
                    Line("Recorded payment", money(recorded.sources.values.total()))
                    Text(timeLabel(receipt?.at))
                    Line("Category", recorded.categoryLabel(pos))
                } else if (payment != null) {
                    DetailField("Category", catalog.category(category)?.name ?: "General") { field = Field.Category }
                }
                if (!match) Text("Match your payment to the recorded amount.", color = MaterialTheme.colorScheme.error)
            }
            if (!linked) PaymentTime("Date and time", at, model.clock) { at = it }
            Input("Note (optional)", note, { note = it })
            if (valid && !legacy && book.owner != null) {
                if (linked && recorded != null) {
                    Line("My spending", money(recorded.personal) + " → " + money(share))
                    Text("No new money moves. Only your share counts toward spending.")
                } else if (payment != null) BalancePreview(pos, payment.sources)
                else Text("Group only. Your budget and accounts stay the same.", style = MaterialTheme.typography.bodySmall)
                if (paid > share) Line("To get back", money(paid - share))
                if (paid < share) Line("You owe", money(share - paid))
                if (!linked) MoneyTotal(if (payment == null) "Your share" else "My spending", share)
            }
            Primary(if (old != null) "Save changes" else if (linked) "Link expense" else "Save expense",
                !busy && cents > 0 && valid && match && label.isNotBlank()) {
                val action = GroupBuy(id, payments.keys.first(), cents, shares, exact, label.trim(),
                    if (payments.size > 1) payments else emptyMap())
                val time = if (linked && old == null) model.clock.millis() else at ?: model.clock.millis()
                val row = model.entry(action, note, time)
                val revised = if (original == null) row else if (row.at == original.at)
                    original.copy(note = row.note, action = action) else row.copy(id = original.id)
                val financial = if (linked) receipt?.let {
                    if (paid > 0) it else it.copy(action = requireNotNull(recorded).copy(cents = share))
                } else payment?.let { model.entry(it, label, time) }
                model.launchChecked {
                    model.submit(home.recordGroupExpense(revised, financial, old?.linked ?: linked, old != null), done)
                }
            }
        }
    }
}
