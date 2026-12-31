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

private fun GroupBuy.art() = purposeArt(label)

internal fun LazyListScope.groupActivity(
    book: GroupBook, events: List<Posted>, today: String, inspect: (Posted) -> Unit,
) {
    for ((day, rows) in events.groupBy { it.entry.day }) {
        item { Section(if (day == today) "Today" else LocalDate.parse(day).format(fullDate)) }
        items(rows, key = { it.entry.id }) { row ->
            val e = row.entry
            when (val a = e.action) {
                is GroupBuy -> ActionRow(a.art(), a.label.ifBlank { e.note.ifBlank { "Group expense" } },
                    a.paidBy.keys.joinToString(" & ") { book.name(it) } + " paid · " + (a.parts.size.takeIf { it > 0 } ?: book.members.size) + " people",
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
    var receipt by remember(action.receipt, home.cursor.revision) { mutableStateOf<Entry?>(null) }
    if (refund == null && action.receipt != null) {
        LedgerRead(action.receipt, home.cursor.revision) { receipt = model.store.detail(requireNotNull(action.receipt))?.entry }
    }
    val cancel = { sheet = ExpenseSheet.Details }
    val loading = refund == null && action.receipt != null && receipt == null
    val step = when {
        loading -> PanelStep("Expense details") { LoadingStatus("Reading personal payment") }
        sheet == ExpenseSheet.Edit -> groupExpenseStep(action.group, book, entry, home, model, busy, cancel, done, receipt)
        sheet == ExpenseSheet.Remove -> {
            val paid = action.myPayment(book)
            var keep by rememberSaveable { mutableStateOf(paid > 0) }
            val cmd = remember(entry, home.cursor.revision, keep) {
                if (refund == null) home.removeGroupExpense(entry, receipt, keep)
                else home.command(remove = listOf(entry.id), reason = "Remove group credit")
            }
            var result by remember(cmd) { mutableStateOf<GroupBook?>(null) }
            var error by remember(cmd) { mutableStateOf<String?>(null) }
            LedgerRead(cmd) {
                try { result = model.store.preview(cmd).cursor.position.groups.getValue(action.group) }
                catch (e: IllegalArgumentException) { error = e.message ?: "Review later group activity." }
            }
            PanelStep(if (refund == null) "Remove expense?" else "Remove credit?", cancel) {
                if (receipt != null) {
                    if (paid > 0 && !action.linked) OptionStrip(listOf("Keep payment", "Reverse payment"), if (keep) 0 else 1) {
                        keep = it == 0
                    }
                    Text(when {
                        keep -> "Keep the original payment. Personal spending becomes " + money(paid) + "."
                        paid == 0L -> "Remove your share from spending. No money moves."
                        else -> "Return " + money(paid) + " to the original balances and remove your share from spending."
                    })
                }
                val after = result
                if (after != null) {
                    GroupImpact(book, after)
                    if (receipt == null) Text("Personal transactions stay unchanged.")
                    Primary("Confirm removal", !busy) { model.submit(cmd, done) }
                } else if (error != null) Text(requireNotNull(error)) else LoadingStatus("Checking shares")
                TextButton(cancel) { Text("Cancel") }
            }
        }
        else -> PanelStep(if (refund == null) "Expense details" else "Credit details", details = true,
            action = if (book.definition.archived) null else ({
                val remove = SheetOption(if (refund == null) "Remove expense" else "Remove credit",
                    destructive = true) { sheet = ExpenseSheet.Remove }
                if (refund == null) SheetOptions("Group expense options", !busy,
                    SheetOption("Edit expense") { sheet = ExpenseSheet.Edit }, remove)
                else SheetOptions("Group credit options", !busy, remove)
            })) {
            MoneyHero(if (refund == null) action.art() else R.drawable.art_refund,
                action.label.ifBlank { "Group expense" }, refund?.cents ?: action.cents)
            Text(timeLabel(entry.at))
            if (entry.note.isNotBlank()) Text(entry.note)
            if (refund == null) {
                Text("Paid by", style = MaterialTheme.typography.titleMedium)
                action.paidBy.forEach { (member, cents) -> Line(book.name(member), money(cents)) }
                if (receipt != null) Choice("View transaction", "My spending " + money(action.myShare(book))) {
                    sheet = ExpenseSheet.Personal
                } else Text("Group only")
                Line("Split", if (action.exact) "Exact amounts" else "Equally")
            } else {
                Line("Received by", book.name(refund.receiver))
                if (refund.link != null) Choice("Linked credit") { sheet = ExpenseSheet.Personal }
            }
            val shares = refund?.shares ?: book.partsFor(id)
            shares.forEach { (member, cents) -> Line(book.name(member), money(cents)) }
        }
    }
    step.Show(close)
    if (sheet == ExpenseSheet.Personal) ReceiptPanel(model, home, requireNotNull(refund?.link ?: action.receipt), busy, cancel)
}

@Composable
private fun GroupImpact(before: GroupBook, after: GroupBook) {
    val old = before.balances()
    val new = after.balances()
    Line("Group total", money(before.total) + " → " + money(after.total))
    Text("Positive means they’re owed money. Negative means they owe money.")
    before.members.forEach { member ->
        val id = member.id
        if (old[id] != new[id]) Line(member.name, money(old.getValue(id)) + " → " + money(new.getValue(id)))
    }
    after.suggestions().forEach { Line(after.name(it.from) + " → " + after.name(it.to), money(it.cents)) }
}
