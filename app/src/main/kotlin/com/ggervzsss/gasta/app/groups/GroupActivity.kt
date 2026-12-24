package com.ggervzsss.gasta.app.groups

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate

private fun GroupBuy.art() = when {
    "taxi" in label.lowercase() -> R.drawable.art_taxi
    "coffee" in label.lowercase() -> R.drawable.art_coffee
    "cabin" in label.lowercase() -> R.drawable.art_home
    else -> purposeArt(label)
}

internal fun LazyListScope.groupActivity(
    book: GroupBook, events: List<Posted>, today: String, inspect: (Posted) -> Unit,
) {
    for ((day, rows) in events.groupBy { it.entry.day }) {
        item { Section(if (day == today) "Today" else LocalDate.parse(day).format(fullDate)) }
        items(rows, key = { it.entry.id }) { row ->
            val e = row.entry
            when (val a = e.action) {
                is GroupBuy -> ActionRow(a.art(), a.label.ifBlank { e.note.ifBlank { "Group expense" } },
                    book.name(a.payer) + " paid · " + (a.parts.size.takeIf { it > 0 } ?: book.members.size) + " people",
                    money(a.cents)) { inspect(row) }
                is Settlement -> ActionRow(R.drawable.art_transfer, book.name(a.from) + " → " + book.name(a.to),
                    if (a.link != null) "Linked transaction" else if (a.account == null) "Group only" else "Settlement",
                    money(a.cents)) { inspect(row) }
                is GroupRefund -> ActionRow(R.drawable.art_refund, "Group credit",
                    "Received by " + book.name(a.receiver), money(a.cents)) { inspect(row) }
                else -> Unit
            }
            HorizontalDivider(color = LocalGastaColors.current.hairline)
        }
    }
}

private enum class ExpenseSheet { Details, Edit, Personal, Remove }

@Composable
internal fun ExpenseDetails(
    row: Posted, book: GroupBook, home: Dashboard, model: GastaModel, busy: Boolean, close: () -> Unit, done: () -> Unit,
) {
    var sheet by rememberSaveable { mutableStateOf(ExpenseSheet.Details) }
    val entry = row.entry
    val refund = entry.action as? GroupRefund
    val id = refund?.receipt ?: entry.id
    val action = book.purchases[id] ?: return
    val cancel = { sheet = ExpenseSheet.Details }
    when (sheet) {
        ExpenseSheet.Edit -> ExpenseEditor(action.group, book, entry, home, model, busy, cancel, done)
        ExpenseSheet.Personal -> ReceiptPanel(model, home, requireNotNull(refund?.link), false, busy, cancel, {})
        ExpenseSheet.Remove -> {
            val cmd = remember(entry, home.cursor.revision) {
                home.command(remove = listOf(entry.id), reason = if (refund == null) "Remove group expense" else "Remove group credit")
            }
            var result by remember(cmd) { mutableStateOf<GroupBook?>(null) }
            var error by remember(cmd) { mutableStateOf<String?>(null) }
            LedgerRead(cmd) {
                try { result = model.store.preview(cmd).cursor.position.groups.getValue(action.group) }
                catch (e: IllegalArgumentException) { error = e.message ?: "Review later group activity." }
            }
            Panel(if (refund == null) "Remove expense?" else "Remove credit?", cancel) {
                val after = result
                if (after != null) {
                    GroupImpact(book, after)
                    Text("Personal transactions stay unchanged.")
                    Primary("Confirm removal", !busy) { model.submit(cmd, done) }
                } else if (error != null) Text(requireNotNull(error)) else LoadingStatus("Checking shares")
            }
        }
        ExpenseSheet.Details -> Panel(if (refund == null) "Expense details" else "Credit details", close, details = true) {
            MoneyHero(if (refund == null) action.art() else R.drawable.art_refund,
                action.label.ifBlank { "Group expense" }, refund?.cents ?: action.cents)
            Text(timeLabel(entry.at))
            if (entry.note.isNotBlank()) Text(entry.note)
            if (refund == null) {
                Line("Paid by", book.name(action.payer))
                Line("Split", if (action.exact) "Exact amounts" else "Equally")
            } else {
                Line("Received by", book.name(refund.receiver))
                if (refund.link != null) Choice("Linked credit") { sheet = ExpenseSheet.Personal }
            }
            val shares = refund?.shares ?: book.partsFor(id)
            shares.forEach { (member, cents) -> Line(book.name(member), money(cents)) }
            if (refund == null && !book.definition.archived) {
                Primary("Edit expense") { sheet = ExpenseSheet.Edit }
            }
            if (!book.definition.archived) TextButton({ sheet = ExpenseSheet.Remove }) {
                Text(if (refund == null) "Remove expense" else "Remove credit", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun GroupImpact(before: GroupBook, after: GroupBook) {
    val old = before.balances()
    val new = after.balances()
    Line("Group total", money(before.total) + " → " + money(after.total))
    Text("Positive balances are owed to the member. Negative balances are what they owe.")
    before.members.forEach { member ->
        val id = member.id
        if (old[id] != new[id]) Line(member.name, money(old.getValue(id)) + " → " + money(new.getValue(id)))
    }
    after.suggestions().forEach { Line(after.name(it.from) + " → " + after.name(it.to), money(it.cents)) }
}
