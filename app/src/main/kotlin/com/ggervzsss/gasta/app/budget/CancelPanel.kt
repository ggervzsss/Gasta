package com.ggervzsss.gasta.app.budget

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.ggervzsss.gasta.app.Funds
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.ActivityRow
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.activity.all
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.ledger.*

private data class CancellationReview(
    val plan: BudgetCancellation,
    val preview: Commit? = null,
    val error: IllegalArgumentException? = null,
)

@Composable
fun CancelPanel(
    model: GastaModel, home: Dashboard, busy: Boolean, dismiss: () -> Unit, transfer: (Funds) -> Unit,
) {
    var review by remember(home.cursor.revision, home.today) { mutableStateOf<CancellationReview?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var inspecting by rememberSaveable { mutableStateOf<String?>(null) }
    var unaffected by rememberSaveable { mutableStateOf(false) }
    if (!home.active) {
        Panel("Budget no longer active", dismiss) {
            Text("The budget day changed or the opening was removed. No additional records were changed.")
            Primary("Done", click = dismiss)
        }
        return
    }
    LedgerRead(home.cursor.revision, home.today) {
        val plan = home.cancellation(model.store.all(Period(home.today, home.today)))
        review = try {
            CancellationReview(plan, plan.command?.let { model.store.preview(it) })
        } catch (error: IllegalArgumentException) {
            CancellationReview(plan, error = error)
        }
    }
    inspecting?.let {
        ReceiptPanel(model, home, it, false, busy, { inspecting = null }, {})
        return
    }
    val ready = review
    if (ready == null) {
        Panel("Review budget", dismiss) { LoadingStatus("Checking affected activity") }
        return
    }
    val plan = ready.plan
    val opening = plan.affected.first { it.entry.action is Start }.entry
    if (editing) {
        OpeningEditor(home, model, opening, busy, { editing = false }, dismiss)
        return
    }
    val reason = ready.error
    val short = reason as? AccountShortfall
    val blocked = ready.preview == null
    val pos = home.position
    Panel(if (blocked) "Budget can’t be cancelled" else "Cancel today’s budget?", dismiss) {
        if (blocked) {
            Text(reason?.message ?: "Review the linked activity before cancelling. No money has changed.",
                color = MaterialTheme.colorScheme.error)
            val linked = plan.blockers + plan.independent.filter { it.entry.id == short?.receiptId }
            if (linked.isNotEmpty()) {
                Text("Blocking activity", style = MaterialTheme.typography.titleMedium)
                linked.forEach { row -> ActivityRow(row, pos, false) { inspecting = row.entry.id } }
            }
            if (short != null && pos.accounts[short.accountId]?.archived == false && plan.affected.any { row ->
                    val move = row.entry.action as? Move
                    move != null && move.destination == short.accountId && CASH in move.sources
                }) {
                Choice("Record return transfer", pos.label(short.accountId) + " → Daily cash") {
                    transfer(Funds(short.accountId, CASH))
                }
            }
        }
        ActionRow(R.drawable.art_deposit, "Edit starting budget", "Keep later activity and correct the opening.") {
            editing = true
        }
        Text("Cancelling only changes your Gasta records. It won’t move money at your bank.",
            style = MaterialTheme.typography.bodyMedium)
        if (blocked) Primary("Keep budget open", click = dismiss)
        Text("Affected activity · " + plan.affected.size, style = MaterialTheme.typography.titleMedium)
        plan.affected.forEach { row -> ActivityRow(row, pos, false) { inspecting = row.entry.id } }
        if (plan.independent.isNotEmpty()) {
            TextButton({ unaffected = !unaffected }) { Text("Unaffected activity · " + plan.independent.size) }
            if (unaffected) plan.independent.forEach { row ->
                ActivityRow(row, pos, false) { inspecting = row.entry.id }
            }
        }
        ready.preview?.let { preview ->
            val after = preview.cursor.position.on(home.today)
            Text("After cancellation", style = MaterialTheme.typography.titleMedium)
            ChangedBalances(home, preview)
            Line("Pending carry-over", money(after.pending.values.total()))
            pos.bills.forEach { (id, bill) ->
                if (bill.paid != after.bills[id]?.paid) Text("Reopen bill · " + bill.name)
            }
            val request = requireNotNull(plan.command)
            Primary("Confirm cancellation", !busy && request.revision == home.cursor.revision) {
                model.submit(request, dismiss)
            }
        }
        if (!blocked) TextButton(dismiss, Modifier.fillMaxWidth()) { Text("Keep budget open") }
    }
}
