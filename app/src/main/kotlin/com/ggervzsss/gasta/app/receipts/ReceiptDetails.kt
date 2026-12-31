package com.ggervzsss.gasta.app.receipts

import com.ggervzsss.gasta.app.activity.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.home.*
import com.ggervzsss.gasta.ledger.*

internal data class ReceiptDetails(
    val item: Posted,
    val related: List<Posted> = emptyList(),
    val available: AvailableChange? = null,
    val source: Posted? = null,
    val loans: Map<String, LoanHistory> = emptyMap(),
    val origin: Action? = null,
    val loanLabels: List<String> = emptyList(),
)

internal suspend fun LedgerStore.receiptDetails(id: String, position: Position): ReceiptDetails? {
    val item = detail(id) ?: return null
    val debts = position.debts.filterValues { it.origin == id }.keys
    val links = relatedActivity(debts + id).filterNot { it.entry.id == id }
    val labels = links.filter { row ->
        (row.entry.action as? LabelLoans)?.loans?.all { it in debts } == true
    }.map { it.entry.id }.distinct()
    val related = links
        .filter { it.entry.action is Repay || it.entry.action is Refund || it.entry.action is CloseDebt || it.entry.action is Settlement }
        .distinctBy { it.entry.id }.sortedByDescending { it.entry.at }
    val action = item.entry.action
    val available = if ((action is Purchase && action.reserve != null) ||
        (action !is Purchase && (CASH in item.effect.changes || action is Hold || action is Release || action is Refill))) {
        item.availableChange(all(Period(item.entry.day, item.entry.day)))
    } else null
    val source = ((action as? Refund)?.receipt ?: action.paymentLink)?.let { detail(it) }
    val loans = if (action is Repay) {
        val ids = action.portions().keys + action.offsets.keys
        loanHistory(position.copy(debts = position.debts.filterKeys { it in ids }))
    } else emptyMap()
    val origin = links.map { it.entry.action }.firstOrNull { it is NoteItem || it is GroupBuy }
    return ReceiptDetails(item, related, available, source, loans, origin, labels)
}

@Composable
internal fun ReceiptHeader(item: Posted, p: Position, zone: String) {
    val purchase = item.entry.action as? Purchase
    val amount = if (purchase?.isSimpleExpense() == true) ActivityAmount(purchase.cents, signed = false)
        else item.activityAmount()
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Illustration(item.activityArt(p), size = 54.dp)
        Text(purchase?.categoryLabel(p) ?: item.title(p), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (amount != null) Text(amount.text(),
            style = MaterialTheme.typography.headlineLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, textAlign = TextAlign.Center,
            color = when {
                !amount.signed -> colors.onSurface
                amount.cents < 0 -> LocalGastaColors.current.debit
                else -> colors.primary
            })
        Text(zone, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
    HorizontalDivider(color = LocalGastaColors.current.hairline)
}

@Composable
internal fun PurchaseDetails(purchase: Purchase, p: Position) {
    val split = purchase.sources.size != 1 || purchase.personal != purchase.cents ||
        purchase.borrowed.isNotEmpty() || purchase.paidByOthers.isNotEmpty() || purchase.treated.isNotEmpty()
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
    if (purchase.groupShare != null) {
        Line("My payment", money(purchase.sources.values.total()))
        Line("My group share", money(purchase.personal))
    } else if (split) Line("Receipt", money(purchase.cents))
    if (purchase.noteCredit > 0) Line("Covered by contributions", money(purchase.noteCredit))
    purchase.held?.let { Line("Held · " + p.funds[it.fund]?.title + " · " + p.label(it.account), money(it.cents)) }
    purchase.sources.forEach { (id, paid) ->
        if (split) Line("Paid from " + p.label(id), money(paid))
        else Line("Paid from", p.label(id))
    }
    if (purchase.reservedCents > 0) Line("From set aside", money(purchase.reservedCents))
    if (split) Line("Personal spending", money(purchase.personal))
    purchase.borrowed.forEach { Line("Borrowed from " + it.person, money(it.cents)) }
    purchase.contributions.forEach { Line(it.person + " contributed", money(it.cents)) }
    purchase.treatsReceived.forEach { Line("Treat from " + it.person, money(it.cents)) }
    purchase.treated.forEach { Line("Treat for " + it.person, money(it.cents)) }
    purchase.advanced.forEach { Line("Lent to " + it.person, money(it.cents)) }
    (purchase.borrowed + purchase.advanced).forEach { person ->
        p.debts[person.id]?.let { debt -> Line("Outstanding · " + person.person, money(debt.due)) }
    }
}
