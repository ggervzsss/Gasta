package com.ggervzsss.gasta.app.receipts

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import com.ggervzsss.gasta.app.design.displayDate
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.design.Illustration
import com.ggervzsss.gasta.app.design.LocalGastaColors
import com.ggervzsss.gasta.app.home.*
import com.ggervzsss.gasta.ledger.*

internal data class ReceiptDetails(
    val item: Posted,
    val related: List<Posted> = emptyList(),
    val available: AvailableChange? = null,
    val source: Posted? = null,
    val loans: Map<String, LoanHistory> = emptyMap(),
)

internal suspend fun LedgerStore.receiptDetails(id: String, position: Position, masked: Boolean): ReceiptDetails? {
    val item = detail(id) ?: return null
    if (masked) return ReceiptDetails(item)
    val debts = position.debts.filterValues { it.origin == id }.keys
    val related = relatedActivity(debts + id).filterNot { it.entry.id == id }
        .filter { it.entry.action is Repay || it.entry.action is Refund || it.entry.action is CloseDebt || it.entry.action is Settlement }
        .distinctBy { it.entry.id }.sortedByDescending { it.entry.at }
    val action = item.entry.action
    val available = if (CASH in item.effect.changes || action is Hold || action is Release || action is Refill) {
        item.availableChange(all(Period(item.entry.day, item.entry.day)))
    } else null
    val source = ((action as? Refund)?.receipt ?: action.paymentLink)?.let { detail(it) }
    val loans = if (action is Repay) {
        val ids = action.portions().keys
        loanHistory(position.copy(debts = position.debts.filterKeys { it in ids }))
    } else emptyMap()
    return ReceiptDetails(item, related, available, source, loans)
}

@Composable
internal fun ReceiptHeader(item: Posted, p: Position, zone: String, masked: Boolean) {
    val amount = item.activityAmount()
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Illustration(item.activityArt(p), 54.dp)
        Text(item.title(p), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (amount != null) Text(if (masked) HIDDEN else amount.text(),
            style = MaterialTheme.typography.headlineLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, textAlign = TextAlign.Center,
            color = when {
                masked || !amount.signed -> colors.onSurface
                amount.cents < 0 -> LocalGastaColors.current.debit
                else -> colors.primary
            })
        Text(zone, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
    HorizontalDivider(color = LocalGastaColors.current.hairline)
}

@Composable
internal fun ReceiptActions(editLabel: String?, edit: () -> Unit, refund: () -> Unit, changes: () -> Unit) {
    val modifier = Modifier.fillMaxWidth()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        @Composable fun action(label: String, click: () -> Unit) {
            FilledTonalButton(click, Modifier.weight(1f).heightIn(min = 48.dp),
                shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(6.dp)) {
                Text(label, textAlign = TextAlign.Center)
            }
        }
        if (editLabel != null) action(editLabel, edit)
        if (editLabel == "Edit expense") action("Record refund", refund)
        action("Changes", changes)
    }
}

@Composable
internal fun PurchaseDetails(purchase: Purchase, p: Position, related: List<Posted>) {
    val split = purchase.sources.size != 1 || purchase.personal != purchase.cents ||
        purchase.borrowed.isNotEmpty() || purchase.contributions.isNotEmpty()
    purchase.billCycle?.let { cycle ->
        val bill = p.bills[cycle.substringBeforeLast(':')]
        val event = bill?.paid?.find { it.cycle == cycle }
        if (event != null) {
            Line("Bill due", event.due.displayDate())
            Line(when {
                event.paidOn < event.due -> "Paid early"
                event.paidOn > event.due -> "Paid late"
                else -> "Paid on time"
            }, event.paidOn)
            if (bill.active) Line("Next due", bill.due.displayDate())
        }
    }
    if (split) Line("Receipt", money(purchase.cents))
    purchase.sources.forEach { (id, paid) ->
        if (split) Line("Paid from " + p.label(id), money(paid))
        else Line("Paid from", p.label(id))
    }
    if (purchase.reservedCents > 0) Line("From set aside", money(purchase.reservedCents))
    Line("Personal spending", money(purchase.personal))
    Line("Category", purchase.categorySnapshot?.name ?: p.catalog.category(purchase.category)?.name ?: "General")
    purchase.borrowed.forEach { Line("Borrowed from " + it.person, money(it.cents)) }
    purchase.contributions.forEach { Line(it.person + " contributed", money(it.cents)) }
    purchase.advanced.forEach { Line("Advanced to " + it.person, money(it.cents)) }
    (purchase.borrowed + purchase.advanced).forEach { person ->
        p.debts[person.id]?.let { debt -> Line("Outstanding · " + person.person, money(debt.due)) }
    }
    val refunds = related.mapNotNull { it.entry.action as? Refund }
    if (refunds.isNotEmpty()) Line("Refunded so far", money(refunds.map { it.cents }.total()))
}
