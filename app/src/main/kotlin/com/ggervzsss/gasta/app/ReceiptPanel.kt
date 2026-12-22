package com.ggervzsss.gasta.app

import com.ggervzsss.gasta.app.receipts.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId

import com.ggervzsss.gasta.app.design.LoadingStatus
import com.ggervzsss.gasta.app.home.title
import com.ggervzsss.gasta.app.entry.Plan
import com.ggervzsss.gasta.app.entry.PlanPanel
import com.ggervzsss.gasta.app.entry.Part
import com.ggervzsss.gasta.app.entry.Role
import com.ggervzsss.gasta.app.presets.CategoryPicker
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private fun Purchase.plan(): Plan {
    val first = sources.keys.firstOrNull()
    return Plan(first, sources.filterKeys { it != first }.mapValues { it.value.decimal() },
        borrowed.map { Part(Role.Borrow, it.person, it.cents.decimal(), it.id) } +
        advanced.map { Part(Role.Advance, it.person, it.cents.decimal(), it.id) } +
        contributions.map { Part(Role.Contribution, it.person, it.cents.decimal(), it.id) })
}

@Composable
fun ReceiptPanel(model: GastaModel, home: Dashboard, id: String, masked: Boolean, busy: Boolean,
    dismiss: () -> Unit, reveal: () -> Unit,
) = ReceiptContent(model, home, id, masked, busy, dismiss, reveal, emptySet())

@Composable
private fun ReceiptContent(model: GastaModel, home: Dashboard, id: String, masked: Boolean, busy: Boolean,
    dismiss: () -> Unit, reveal: () -> Unit, ancestors: Set<String>,
) {
    var inspect by rememberSaveable(id) { mutableStateOf<String?>(null) }
    inspect?.let { next ->
        key(next) { ReceiptContent(model, home, next, masked, busy, { inspect = null }, reveal, ancestors + id) }
        return
    }
    val p = home.position
    var mode by rememberSaveable(id) { mutableStateOf("") }
    var data by remember(home.cursor.revision, id, masked) { mutableStateOf<ReceiptDetails?>(null) }
    var missing by remember(home.cursor.revision, id, masked) { mutableStateOf(false) }
    LedgerRead(home.cursor.revision, id, masked) {
        data = model.store.receiptDetails(id, p, masked)
        missing = data == null
    }
    val details = data
    if (details == null) {
        Panel(if (missing) "Entry unavailable" else "Transaction", dismiss) {
            if (missing) Text("Review Changes in History for earlier versions.")
            else LoadingStatus("Opening receipt")
        }
        return
    }
    val item = details.item
    val related = details.related
    val entry = item.entry
    val a = entry.action
    val purchase = a as? Purchase
    val title = item.title(p)
    val zone = LocalDateTime.parse(entry.localTime).format(DateTimeFormatter.ofPattern("MMM d, uuuu · h:mm a"))
    var preview by remember { mutableStateOf<Command?>(null) }
    var outcome by remember { mutableStateOf<Commit?>(null) }
    var reconciliation by remember { mutableStateOf<ClosedDayChange?>(null) }
    fun stage(command: Command) {
        model.launchChecked {
            val result = model.store.preview(command)
            outcome = result
            preview = command
        }
    }
    fun review(command: Command) {
        val change = home.closedChange(command, entry)
        if (change != null && (change.needed > 0 || change.allocate > 0)) reconciliation = change
        else stage(command)
    }
    @Composable fun confirmation() {
        if (preview == null || outcome == null) return
        val command = preview!!
        Panel(command.reason, { preview = null }) {
            Text(title)
            Text(zone)
            command.replace.find { it.id == entry.id && it.at != entry.at }?.let { replacement ->
                Text("Revised time · " + replacement.localTime.replace('T',' ') + " · " + replacement.zone)
                Line("Revised budget day", replacement.day)
            }
            val refund = command.add.firstOrNull { it.action is Refund }
            val labels = if (purchase != null && refund != null) purchase.refundLabels(refund) else emptyMap()
            ChangedBalances(home, outcome!!, labels)
            command.add.mapNotNull { it.action as? Refund }.forEach {
                Line("Received",money(it.cents))
                Line("Your refund",money(it.mine))
                Line("Other participants",money(it.others.values.total()))
            }
            if (purchase != null && mode != "Refund")
                Line("Personal spending", money(purchase.personal) + " → " + money((command.replace.firstOrNull()?.action as? Purchase)?.personal ?: 0L))
            if (command.remove.isNotEmpty()) Text("This removes the entry from totals and keeps its correction history. No real money moves.")
            Primary("Confirm", !busy) { model.submit(command, dismiss) }
            TextButton({ preview = null }) { Text("Go back") }
        }
    }
    val close = { if (mode.isEmpty() || masked) dismiss() else mode = "" }
    Panel(mode.ifEmpty { "Transaction details" }, close) {
        if (mode.isEmpty()) ReceiptHeader(item, p, zone, masked)
        else Text(zone + " · " + entry.zone)
        Line("Budget day", entry.day)
        if (masked) {
            Text("Amounts hidden")
            Primary("View amounts and actions", click = reveal)
            return@Panel
        }
        when (mode) {
            "Changes" -> {
                var changes by remember { mutableStateOf<List<com.ggervzsss.gasta.ledger.Record>>(emptyList()) }
                LedgerRead(id) { changes = model.store.changes(id) }
                changes.forEach { record ->
                    val revision = record.command
                    Text(revision.reason.ifBlank { "Original entry" }, style = MaterialTheme.typography.titleMedium)
                    val old = (revision.add + revision.replace).find { it.id == id }
                    old?.let { EntryVersion(p,it) }
                }
            }
            "Edit expense" -> if (purchase != null) {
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
            "Refund" -> if (purchase != null) {
                val plan = remember(details, p) {
                    p.refundPlan(id, purchase, related.mapNotNull { it.entry.action as? Refund })
                }
                RefundFields(plan, p, busy) { refund ->
                    review(home.command(add = listOf(model.entry(refund)), reason = "Record refund"))
                }
            }
            else -> {
                details.available?.let {
                    Line("Available before", money(it.before))
                    Line("Available after", money(it.after))
                }
                if (purchase != null) PurchaseDetails(purchase, p, related)
                when (a) {
                    is Refund -> {
                        Line("Your refund",money(a.mine))
                        Line("Other participants",money(a.others.values.total()))
                        details.source?.let { source ->
                            Choice("Original receipt", source.title(p)) {
                                if (source.entry.id in ancestors) dismiss() else inspect = source.entry.id
                            }
                        }
                    }
                    is Repay -> {
                        p.debts[a.loan]?.let { Text(it.person) }
                        Line("Principal",money(a.principal))
                        if (a.interest != 0L) Line("Interest",money(a.interest))
                        if (a.link != null) Text("Linked movement · unlinking keeps the original transfer.")
                        else if (a.account == null) Text("Record only · no tracked money moved.")
                    }
                    is Loan -> Line("Principal",money(a.cents))
                    is CloseDebt -> Line(if (a.gift) "Gift" else "Loss",money(a.cents))
                    is Hold -> Line("Set aside",money(a.cents))
                    is Refill -> Line("Added to reserve",money(a.cents))
                    is Release -> Text(a.cents?.let(::money) ?: "Released the remaining amount")
                    is Claim -> Line("From budget day",a.fromDay)
                    else -> Unit
                }
                if (purchase == null) item.effect.changes.forEach { (key, value) ->
                    if (key != CASH) Line(p.label(key), money(value))
                }
                if (entry.note.isNotBlank() && title != entry.note) Line("Note", entry.note)
                if (a is External && a.kind in listOf(FlowKind.Increase, FlowKind.Decrease)) {
                    Text("Budget adjustments don’t count as expenses.", style = MaterialTheme.typography.bodySmall)
                }
                ReceiptActions(purchase != null, { mode = "Edit expense" }, { mode = "Refund" }, { mode = "Changes" })
                if (related.isNotEmpty()) {
                    Text("Linked activity",style = MaterialTheme.typography.titleMedium)
                    Text("Review these entries before reversing their source.")
                    related.forEach { child ->
                        Choice(child.title(p),child.entry.day) {
                            if (child.entry.id in ancestors) dismiss() else inspect = child.entry.id
                        }
                    }
                }
                if (a !is OpenAccount && a !is Claim && a !is Start && a !is UpdateAccount) {
                    TextButton({
                        review(home.command(remove = listOf(id), reason = "Remove entry"))
                    }, Modifier.fillMaxWidth(), enabled = !busy) {
                        Text("Remove entry", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
    if (masked) return
    confirmation()
    reconciliation?.let {
        ClosedDayPanel(model, home, it, { reconciliation = null }) { cmd ->
            reconciliation = null
            stage(cmd)
        }
    }
}
