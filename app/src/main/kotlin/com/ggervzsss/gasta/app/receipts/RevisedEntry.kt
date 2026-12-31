package com.ggervzsss.gasta.app.receipts

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import com.ggervzsss.gasta.app.activity.categoryLabel
import com.ggervzsss.gasta.app.activity.title
import com.ggervzsss.gasta.app.budget.ChangedBalances
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun RevisedEntry(position: Position,entry: Entry) {
    Text(Posted(entry,0,Effect()).title(position))
    when (val a = entry.action) {
        is Purchase -> {
            Line("Receipt",money(a.cents))
            a.held?.let { Line("Held · " + position.funds[it.fund]?.title, money(it.cents)) }
            Line("Personal spending",money(a.personal))
            Line("Category",a.categoryLabel(position))
            a.sources.forEach { (key,amount) -> Line(position.label(key),money(amount)) }
            a.borrowed.forEach { Line("Borrowed from " + it.person,money(it.cents)) }
            a.treatsReceived.forEach { Line("Treat from " + it.person, money(it.cents)) }
            a.treated.forEach { Line("Treat for " + it.person, money(it.cents)) }
            a.advanced.forEach { Line("Lent to " + it.person,money(it.cents)) }
            a.contributions.forEach { Line("Contributed by " + it.person,money(it.cents)) }
        }
        is Repay -> {
            Line("Applied to debt",money(a.principal))
            if (a.interest > 0) Line("Extra interest",money(a.interest))
        }
        is Move -> a.sources.forEach { (id,value) -> Line(position.label(id) + " → " + position.label(a.destination),money(value)) }
        is Claim -> Line("From " + a.fromDay,money(a.cents))
        is FundEntry -> Line(a.kind.label, money(a.cents))
        is External -> Line(position.label(a.account),money(a.cents))
        is Refund -> Line("Received",money(a.cents))
        is Loan -> com.ggervzsss.gasta.app.loans.LoanBreakdown(a, position)
        is Start -> {
            Line("New cash",money(a.fresh))
            a.sources.forEach { (key,amount) -> Line(position.label(key),money(amount)) }
        }
        is OpenAccount -> Line("Opening balance",money(a.cents))
        is OpenSheet -> Line(a.title,money(a.cents))
        is Group -> Text(a.title)
        is GroupRefund -> Line("Group credit", money(a.cents))
        is GroupBuy -> Line("Group purchase",money(a.cents))
        is Settlement -> Line("Settlement",money(a.cents))
        is Hold -> Line(a.purpose,money(a.cents))
        is Refill -> Line("Added",money(a.cents))
        is Release -> Text(a.cents?.let(::money) ?: "Released all")
        is CloseDebt -> Line(if (a.gift) "Gift" else "Loss",money(a.cents))
        else -> Unit
    }
    if (entry.note.isNotBlank() && entry.action !is Purchase) Text(entry.note)
}

@Composable
internal fun ReceiptReview(
    home: Dashboard, entry: Entry, title: String, zone: String, command: Command, outcome: Commit,
    busy: Boolean, cancel: () -> Unit, confirm: () -> Unit,
) {
    val id = entry.id
    val a = entry.action
    val purchase = a as? Purchase
    val p = home.position
    Text(title)
    Text(zone)
    command.replace.find { it.id == entry.id && it.at != entry.at }?.let { replacement ->
        Text("Revised time · " + replacement.localTime.replace('T',' ') + " · " + replacement.zone)
        if (replacement.day != entry.day) Line("Revised budget day", replacement.day.displayDate())
    }
    command.replace.find { it.id == entry.id && it.action !is Purchase }?.let { replacement ->
        Text("Revised entry", style = MaterialTheme.typography.titleMedium)
        RevisedEntry(p, replacement)
    }
    PaymentReview(a, home, outcome, id in command.remove)
    ChangedBalances(home, outcome)
    if (purchase != null)
        Line("Personal spending", money(purchase.personal) + " → " + money((command.replace.firstOrNull()?.action as? Purchase)?.personal ?: 0L))
    if (id in command.remove) Text("This removes the entry from your totals. No real money moves.")
    val revised = command.replace.find { it.id == entry.id }?.action as? Purchase
    revised?.treatsReceived?.forEach { Line("Treat from " + it.person, money(it.cents)) }
    if (revised?.reserve != null) Line("From set aside", money(revised.reservedCents))
    val supplement = revised?.reserveSupplement ?: 0L
    val button = if (supplement > 0) "Use ${money(supplement)} from available cash" else "Confirm"
    if (supplement > 0 || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) {
        Primary(button, !busy, confirm)
        TextButton(cancel, Modifier.fillMaxWidth(), enabled = !busy) { Text("Go back") }
    } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        TextButton(cancel, Modifier.weight(1f), enabled = !busy) { Text("Go back") }
        Box(Modifier.weight(1.4f)) { Primary(button, !busy, confirm) }
    }
}
