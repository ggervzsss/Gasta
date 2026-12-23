package com.ggervzsss.gasta.app.groups

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import kotlin.math.abs

@Composable
private fun Initial(member: Member) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.size(38.dp).clearAndSetSemantics {}, shape = CircleShape,
        color = if (member.owner) colors.primary else colors.surfaceContainer) {
        Box(contentAlignment = Alignment.Center) {
            Text(member.name.trim().take(1).uppercase(), style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
internal fun GroupHero(book: GroupBook, net: Map<String, Long>, shares: Map<String, Long>, show: () -> Unit) {
    val owner = book.owner
    val amount = net[owner] ?: book.total
    Surface(show, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
                book.members.take(6).forEach { Initial(it) }
                if (book.members.size > 6) Text("+${book.members.size - 6}", Modifier.padding(start = 10.dp))
            }
            Text(when {
                owner == null -> "Group total"
                amount < 0 -> "You owe"
                amount > 0 -> "Owed to you"
                else -> "Your balance"
            }, style = MaterialTheme.typography.bodyMedium)
            Text(money(abs(amount)), style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center,
                color = if (amount < 0) LocalGastaColors.current.debit else LocalGastaColors.current.amount)
            val caption = if (owner != null) "My share ${money(shares.getValue(owner))} · Group total ${money(book.total)}"
                else "${book.members.size} people · ${book.purchases.size} expenses"
            Text(caption, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun MemberRow(member: Member, share: Long, balance: Long, show: () -> Unit) {
    Surface(show, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.heightIn(min = 68.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Initial(member)
            Column(Modifier.weight(1f)) {
                Text(member.name, style = MaterialTheme.typography.titleMedium)
                Text("Share " + money(share), style = MaterialTheme.typography.bodySmall)
            }
            Column(Modifier.widthIn(max = 132.dp), horizontalAlignment = Alignment.End) {
                Text(money(abs(balance)), style = MaterialTheme.typography.titleSmall,
                    color = if (balance < 0) LocalGastaColors.current.debit else LocalGastaColors.current.amount)
                Text(if (balance < 0) "Owes" else if (balance > 0) "Is owed" else "Settled",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun MemberSummary(
    book: GroupBook, selected: String?, close: () -> Unit, view: () -> Unit, settle: (Suggestion?) -> Unit,
) {
    val id = selected ?: book.owner
    val payments = book.settlements.values
    Panel(if (selected == null) "Group summary" else "Member balance", close) {
        MoneyHero(book.definition.icon.art, book.definition.title, book.total)
        if (id != null) {
            val net = book.balances().getValue(id)
            Text(book.name(id), style = MaterialTheme.typography.titleMedium)
            Line("Paid for expenses", money(book.purchases.values.filter { it.payer == id }.map { it.cents }.total()))
            Line("Share", money(book.share().getValue(id)))
            Line("Settlements sent", money(payments.filter { it.from == id }.map { it.cents }.total()))
            Line("Settlements received", money(payments.filter { it.to == id }.map { it.cents }.total()))
            val refunds = book.refunds.values.filter { it.receiver == id }.map { it.cents }.total()
            if (refunds > 0) Line("Merchant refunds", money(refunds))
            MoneyTotal(if (net < 0) "Owes" else if (net > 0) "Is owed" else "Settled", abs(net))
            if (selected != null && !book.definition.archived) {
                book.suggestions().filter { it.from == id || it.to == id }.forEach {
                    Choice(book.pairLabel(it), money(it.cents)) { settle(it) }
                }
            }
        }
        if (selected == null) Primary("View members", click = view)
    }
}
