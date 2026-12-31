package com.ggervzsss.gasta.app.receipts

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.activity.title
import com.ggervzsss.gasta.app.budget.ClosedDayPanel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private enum class ReceiptMode { Details, Movement, Expense, HeldRefund }

@Composable
fun ReceiptPanel(model: GastaModel, home: Dashboard, id: String, busy: Boolean,
    dismiss: () -> Unit,
) {
    receiptStep(model, home, id, busy, dismiss, emptySet()).Show(dismiss)
}

@Composable
private fun receiptStep(model: GastaModel, home: Dashboard, id: String, busy: Boolean,
    dismiss: () -> Unit, ancestors: Set<String>,
): PanelStep {
    var inspect by rememberSaveable(id) { mutableStateOf<String?>(null) }
    val p = home.position
    var mode by rememberSaveable(id) { mutableStateOf(ReceiptMode.Details) }
    var data by remember(home.cursor.revision, id) { mutableStateOf<ReceiptDetails?>(null) }
    var missing by remember(home.cursor.revision, id) { mutableStateOf(false) }
    LedgerRead(home.cursor.revision, id) {
        data = model.store.receiptDetails(id, p)
        missing = data == null
    }
    val details = data
    var preview by remember { mutableStateOf<Pair<Command, Commit>?>(null) }
    var reconciliation by remember { mutableStateOf<ClosedDayChange?>(null) }
    val action = details?.item?.entry?.action
    val command = preview?.first
    val panelTitle = when {
        missing -> "Entry unavailable"
        details == null -> "Transaction"
        command != null -> if (command.replace.any { it.id == id } && action?.paymentLink == null)
            "Review changes" else command.reason
        mode == ReceiptMode.HeldRefund -> "Refund held funds"
        mode == ReceiptMode.Expense -> "Edit expense"
        mode == ReceiptMode.Movement -> action?.movementEdit ?: "Edit movement"
        action is Purchase -> "Expense details"
        else -> "Transaction details"
    }
    val stepBack: (() -> Unit)? = when {
        command != null -> ({ preview = null })
        mode != ReceiptMode.Details -> ({ mode = ReceiptMode.Details })
        else -> null
    }
    val editorState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val child = inspect
    if (child != null) return key(child) {
        receiptStep(model, home, child, busy, { inspect = null }, ancestors + id)
    }
    reconciliation?.let {
        ClosedDayPanel(model, home, it, { reconciliation = null }) { cmd ->
            reconciliation = null
            preview = cmd
        }
    }
    if (details == null) return PanelStep(panelTitle, stepBack ?: dismiss.takeIf { ancestors.isNotEmpty() },
        details = true, scrollKey = id to mode) {
        if (missing) Text("This transaction is no longer available.")
        else LoadingStatus("Opening receipt")
    }
    val item = details.item
    val related = details.related
    val entry = item.entry
    val a = entry.action
    val purchase = a as? Purchase
    val held = purchase?.held
    val refundable = (held?.cents ?: 0L) - related.mapNotNull { (it.entry.action as? Refund)?.held?.cents }.total()
    val routine = details.origin == null && purchase != null && purchase.isSimpleExpense() && entry.day == home.today &&
        related.isEmpty() && ancestors.isEmpty()
    val title = item.title(p)
    val zone = LocalDateTime.parse(entry.localTime).format(DateTimeFormatter.ofPattern("MMM d, uuuu · h:mm a"))
    fun review(command: Command) {
        val replacement = command.replace.singleOrNull()
        if (routine && replacement?.day == home.today &&
            (replacement.action as? Purchase)?.isSimpleExpense() == true) {
            model.submit(command, dismiss)
            return
        }
        val change = home.closedChange(command, entry)
        if (change != null && (change.needed > 0 || change.allocate > 0)) reconciliation = change
        else model.launchChecked { preview = command to model.store.preview(command) }
    }
    val removal = when {
        details.origin != null || stepBack != null -> null
        a is OpenAccount || a is Claim || a is Start || a is UpdateAccount -> null
        a is Purchase -> if (a.billCycle == null) "Delete expense" else "Undo payment"
        a is Repay -> if (a.offsets.isEmpty()) "Undo repayment" else "Undo offset"
        a is Settlement -> "Undo settlement"
        else -> "Remove entry"
    }
    fun remove(label: String) {
        val removal = home.command(remove = listOf(id) + details.loanLabels, reason = label)
        if (routine) model.deleteExpense(home, entry, removal, dismiss) else review(removal)
    }
    return PanelStep(panelTitle, stepBack ?: dismiss.takeIf { ancestors.isNotEmpty() },
        details = stepBack == null, scrollKey = id to (if (command != null) "review" else mode),
        action = if (removal == null) null else ({
            val actions = buildList {
                if (purchase != null && purchase.noteCredit == 0L)
                    add(SheetOption("Edit expense") { mode = ReceiptMode.Expense })
                if (a is FundEntry && a.movementEdit != null)
                    add(SheetOption("Edit held funds") { mode = ReceiptMode.Movement })
                if (held != null && refundable > 0)
                    add(SheetOption("Refund held funds") { mode = ReceiptMode.HeldRefund })
                add(SheetOption(removal, destructive = true) { remove(removal) })
            }
            SheetOptions(if (purchase != null) "Expense options" else "Transaction options", !busy, *actions.toTypedArray())
        })) {
        preview?.let { (change, outcome) ->
            ReceiptReview(home, entry, title, zone, change, outcome, busy, { preview = null }) {
                model.submit(change, dismiss)
            }
            return@PanelStep
        }
        editorState.SaveableStateProvider(id) {
            if (mode == ReceiptMode.Details) ReceiptHeader(item, p, zone)
            else if (mode == ReceiptMode.Movement) Text(zone + " · " + entry.zone)
            if (entry.localTime.take(10) != entry.day)
                Line("Budget day", entry.day.displayDate())
            when (mode) {
                ReceiptMode.HeldRefund -> if (held != null) {
                    var amount by rememberSaveable { mutableStateOf(refundable.decimal()) }
                    val n = amount.cents() ?: 0L
                    ProtectSheetChanges(amount != refundable.decimal())
                    Line("Return to", p.funds.getValue(held.fund).title)
                    Line("Account", p.label(held.account))
                    Input("Refund (₱)", amount, { amount = it }, true)
                    Line("Refundable", money(refundable))
                    val active = p.funds[held.fund]?.completed == false
                    if (!active) Text("Reopen this fund before refunding it.")
                    Primary("Record refund", !busy && active && n in 1..refundable) {
                        val refund = Refund(id, held.account, n, 0L, held = held.copy(cents = n))
                        model.submit(home.command(add = listOf(model.entry(refund))), dismiss)
                    }
                }
                ReceiptMode.Movement -> MovementEditor(model, home, entry, busy, ::review)
                ReceiptMode.Expense -> if (purchase != null) {
                    PurchaseEditor(model, home, entry, purchase, details.available?.reservedBefore ?: 0L, routine, ::review)
                }
                ReceiptMode.Details -> {
                    details.available?.let {
                        Line("Available before", money(it.before))
                        Line("Available after", money(it.after))
                    }
                    if (purchase != null) PurchaseDetails(purchase, p)
                    when (a) {
                        is Refund -> {
                            Line("Your credit", money(a.mine))
                            if (a.others.isNotEmpty()) Line("Other participants", money(a.others.values.total()))
                            details.source?.let { source ->
                                Choice("Original receipt", source.title(p)) {
                                    if (source.entry.id in ancestors) dismiss() else inspect = source.entry.id
                                }
                            }
                        }
                        is Repay, is Settlement -> PaymentLink(entry, details, home, busy, { next ->
                            if (next in ancestors) dismiss() else inspect = next
                        }, ::review)
                        is Loan -> com.ggervzsss.gasta.app.loans.LoanBreakdown(a, p)
                        is CloseDebt -> Line(if (a.gift) "Gift" else "Loss",money(a.cents))
                        is Hold -> Line("Set aside",money(a.cents))
                        is Refill -> Line("Added to reserve",money(a.cents))
                        is Release -> Text(a.cents?.let(::money) ?: "Released the remaining amount")
                        is Claim -> Line("From budget day",a.fromDay.displayDate())
                        else -> Unit
                    }
                    if (purchase == null) entry.fundId()?.let { key ->
                        val f = p.funds[key]
                        Line("Held funds", f?.title.orEmpty())
                        if (f != null && f.title != f.owner) Line("Held for", f.owner)
                        if (a is InterestCredit) {
                            Line("Held interest", money(a.held?.cents ?: 0L))
                            Line("Your interest", money(item.effect.income))
                        }
                        if (a is FundEntry && a.kind == FundKind.Keep) Line("Personal money in", money(a.cents))
                    }
                    if (purchase == null) item.effect.changes.forEach { (key, value) ->
                        if (key != CASH) Line(p.label(key), money(value))
                    }
                    if (entry.note.isNotBlank() && (purchase != null || title != entry.note)) Line("Note", entry.note)
                    when (val origin = details.origin) {
                        is NoteItem -> Line("Money note", p.sheets[origin.sheet]?.title?.ifBlank { "Untitled" } ?: "Money Notes")
                        is GroupBuy -> Line("Group", p.groups[origin.group]?.definition?.title ?: "Groups")
                        else -> Unit
                    }
                    if (details.origin is GroupBuy) Text("Manage this expense in Groups.")
                    if (details.origin is NoteItem) Text("See previous entries in Money Notes.")
                    if (a is External && a.contributor != null) Line("Contribution from", a.contributor.orEmpty())
                    else if (a is External && a.kind in listOf(FlowKind.Increase, FlowKind.Decrease)) {
                        Text("Budget adjustments don’t count as expenses.", style = MaterialTheme.typography.bodySmall)
                    }
                    val editLabel = a.movementEdit
                    if (purchase == null && a !is FundEntry && editLabel != null && details.origin == null &&
                        (a as? External)?.contributor == null) Primary(editLabel, !busy) {
                        mode = ReceiptMode.Movement
                    }
                    if (related.isNotEmpty()) {
                        Text("Linked activity",style = MaterialTheme.typography.titleMedium)
                        related.forEach { child ->
                            Choice(child.title(p),child.entry.day.displayDate()) {
                                if (child.entry.id in ancestors) dismiss() else inspect = child.entry.id
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun Purchase.isSimpleExpense() = noteCredit == 0L && groupShare == null && sources.size == 1 && plainPayment

private fun GastaModel.deleteExpense(home: Dashboard, original: Entry, command: Command, close: () -> Unit) {
    val notice = SaveNotice("Transaction removed") {
        launchChecked {
            val current = store.home()
            require(current.today == home.today && current.cursor.generation == command.generation &&
                current.cursor.revision == command.revision + 1 && store.detail(original.id) == null) {
                "The ledger changed. Check History before re-entering this expense."
            }
            // Journal IDs cannot be reused. Repost the same details only if every balance reconciles.
            val restore = current.command(add = listOf(original.copy(id = newId())), reason = "Undo deletion")
            require(store.preview(restore).cursor.position.on(current.today) == home.position) {
                "Couldn’t restore the original balances. Check History."
            }
            submitWithNotice(restore, SaveNotice("Expense restored")) {}
        }
    }
    submitWithNotice(command, notice, close)
}
