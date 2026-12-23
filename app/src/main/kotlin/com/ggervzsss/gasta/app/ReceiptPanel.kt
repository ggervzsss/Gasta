package com.ggervzsss.gasta.app

import com.ggervzsss.gasta.app.receipts.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import com.ggervzsss.gasta.app.design.displayDate
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.ggervzsss.gasta.ledger.*

import com.ggervzsss.gasta.app.design.LoadingStatus
import com.ggervzsss.gasta.app.home.title
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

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
        val heading = if (command.replace.any { it.id == entry.id } && a.paymentLink == null)
            "Review changes" else command.reason
        Panel(heading, { preview = null }) {
            Text(title)
            Text(zone)
            command.replace.find { it.id == entry.id && it.at != entry.at }?.let { replacement ->
                Text("Revised time · " + replacement.localTime.replace('T',' ') + " · " + replacement.zone)
                Line("Revised budget day", replacement.day.displayDate())
            }
            val refund = command.add.firstOrNull { it.action is Refund }
            val labels = if (purchase != null && refund != null) purchase.refundLabels(refund) else emptyMap()
            command.replace.find { it.id == entry.id && it.action !is Purchase }?.let { replacement ->
                Text("Revised entry", style = MaterialTheme.typography.titleMedium)
                EntryVersion(p, replacement)
            }
            PaymentReview(a, home, outcome!!, id in command.remove)
            ChangedBalances(home, outcome!!, labels)
            command.add.mapNotNull { it.action as? Refund }.forEach {
                Line("Received",money(it.cents))
                Line("Your refund",money(it.mine))
                Line("Other participants",money(it.others.values.total()))
            }
            if (purchase != null && mode != "Refund")
                Line("Personal spending", money(purchase.personal) + " → " + money((command.replace.firstOrNull()?.action as? Purchase)?.personal ?: 0L))
            if (id in command.remove) Text("This removes the entry from totals and keeps its correction history. No real money moves.")
            val revised = command.replace.find { it.id == entry.id }?.action as? Purchase
            if (revised?.reserve != null) Line("From set aside", money(revised.reservedCents))
            val supplement = revised?.reserveSupplement ?: 0L
            val button = if (supplement > 0) "Use ${money(supplement)} from available cash" else "Confirm"
            Primary(button, !busy) { model.submit(command, dismiss) }
            TextButton({ preview = null }) { Text("Go back") }
        }
    }
    val close = { if (mode.isEmpty() || masked) dismiss() else mode = "" }
    val editorState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    if (masked || (preview == null && reconciliation == null)) Panel(mode.ifEmpty { "Transaction details" }, close) {
        editorState.SaveableStateProvider(id) {
            if (mode.isEmpty()) ReceiptHeader(item, p, zone, masked)
            else Text(zone + " · " + entry.zone)
            Line("Budget day", entry.day.displayDate())
            if (masked) {
                Text("Amounts hidden")
                Primary("View amounts and actions", click = reveal)
                return@SaveableStateProvider
            }
            when (mode) {
                a.movementEdit -> MovementEditor(model, home, entry, busy, ::review)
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
                    PurchaseEditor(model, home, entry, purchase, details.available?.reservedBefore ?: 0L, ::review)
                }
                "Refund" -> if (purchase != null) {
                    val plan = remember(details, p) {
                        p.refundPlan(id, purchase, related.mapNotNull { it.entry.action as? Refund })
                    }
                    var refundAt by rememberSaveable { mutableStateOf<Long?>(null) }
                    com.ggervzsss.gasta.app.budget.MovementTime(home.today, refundAt, model, "Refund time") { refundAt = it }
                    RefundFields(plan, p, busy) { refund ->
                        val credit = model.entry(refund, at = refundAt ?: model.clock.millis())
                        review(home.command(add = listOf(credit), reason = "Record refund"))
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
                        is Repay, is Settlement -> PaymentLink(entry, details, home, busy, { next ->
                            if (next in ancestors) dismiss() else inspect = next
                        }, ::review)
                        is Loan -> Line("Principal",money(a.cents))
                        is CloseDebt -> Line(if (a.gift) "Gift" else "Loss",money(a.cents))
                        is Hold -> Line("Set aside",money(a.cents))
                        is Refill -> Line("Added to reserve",money(a.cents))
                        is Release -> Text(a.cents?.let(::money) ?: "Released the remaining amount")
                        is Claim -> Line("From budget day",a.fromDay.displayDate())
                        else -> Unit
                    }
                    if (purchase == null) item.effect.changes.forEach { (key, value) ->
                        if (key != CASH) Line(p.label(key), money(value))
                    }
                    if (entry.note.isNotBlank() && title != entry.note) Line("Note", entry.note)
                    if (a is External && a.kind in listOf(FlowKind.Increase, FlowKind.Decrease)) {
                        Text("Budget adjustments don’t count as expenses.", style = MaterialTheme.typography.bodySmall)
                    }
                    val editLabel = if (purchase != null) "Edit expense" else a.movementEdit
                    ReceiptActions(editLabel, { mode = requireNotNull(editLabel) }, { mode = "Refund" }, { mode = "Changes" })
                    if (related.isNotEmpty()) {
                        Text("Linked activity",style = MaterialTheme.typography.titleMedium)
                        Text("Review these entries before reversing their source.")
                        related.forEach { child ->
                            Choice(child.title(p),child.entry.day.displayDate()) {
                                if (child.entry.id in ancestors) dismiss() else inspect = child.entry.id
                            }
                        }
                    }
                    if (a !is OpenAccount && a !is Claim && a !is Start && a !is UpdateAccount) {
                        val removal = when (a) {
                            is Purchase -> if (a.billCycle == null) "Remove entry" else "Undo payment"
                            is Repay -> "Undo repayment"
                            is Settlement -> "Undo settlement"
                            else -> "Remove entry"
                        }
                        TextButton({
                            review(home.command(remove = listOf(id), reason = removal))
                        }, Modifier.fillMaxWidth(), enabled = !busy) {
                            Text(removal, color = MaterialTheme.colorScheme.error)
                        }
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
