package com.ggervzsss.gasta.app.groups

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.design.PaymentTime
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun GroupRefundPanel(
    home: Dashboard, book: GroupBook, expense: String, model: GastaModel, busy: Boolean,
    close: () -> Unit, done: () -> Unit,
) {
    val buy = book.purchases.getValue(expense)
    val left = remember(book, expense) { book.refundable(expense).values.total() }
    var receiver by rememberSaveable { mutableStateOf(buy.payer) }
    var at by rememberSaveable { mutableStateOf<Long?>(null) }
    var amount by rememberSaveable { mutableStateOf("") }
    var linkMode by rememberSaveable { mutableStateOf(false) }
    var link by rememberSaveable { mutableStateOf<String?>(null) }
    var choose by rememberSaveable { mutableStateOf(false) }
    val cents = amount.cents() ?: 0L
    val proposed = if (cents in 1..left) book.returnMoney(expense, receiver, cents, link) else null
    var preview by remember { mutableStateOf<Pair<Command, GroupBook>?>(null) }
    val quote = preview
    if (choose) Panel("Received by", { choose = false }) {
        book.members.forEach {
            Choice(it.name, selected = receiver == it.id) {
                receiver = it.id
                link = null
                linkMode = false
                choose = false
            }
        }
    } else if (quote != null) Panel("Review group refund", { preview = null }) {
        Line("Received by " + book.name(receiver), money(cents))
        Text(if (link == null) "Group only. Your balances stay the same."
            else "The personal refund is already recorded. It won’t be credited again.")
        GroupImpact(book, quote.second)
        Primary("Confirm refund", !busy) { model.submit(quote.first, done) }
    } else Panel("Merchant refund", close) {
        Line("Remaining refundable", money(left))
        Input("Refund amount (₱)", amount, { amount = it; link = null }, true)
        if (cents > left) Text("Refund up to ${money(left)}.", color = MaterialTheme.colorScheme.error)
        Choice("Received by", book.name(receiver)) { choose = true }
        if (receiver == book.owner) {
            Choice("Group only", selected = !linkMode) { linkMode = false; link = null }
            Choice("Link personal refund", selected = linkMode) { linkMode = true }
        }
        if (linkMode) MovementPicker(home, model, cents, link, refunds = true) { link = it }
        else PaymentTime("Refund date and time", at, model) { at = it }
        if (proposed != null) {
            Text("Returned to each share", style = MaterialTheme.typography.titleMedium)
            proposed.shares.forEach { (id, n) -> Line(book.name(id), money(n)) }
        }
        Primary("Review refund", !busy && proposed != null && (!linkMode || link != null)) {
            model.launchChecked {
                val action = requireNotNull(proposed)
                val whenPaid = link?.let { requireNotNull(model.store.detail(it)).entry.at } ?: at ?: model.clock.millis()
                val command = home.command(add = listOf(model.entry(action, at = whenPaid)))
                val result = model.store.preview(command)
                preview = command to result.cursor.position.groups.getValue(action.group)
            }
        }
    }
}

@Composable
internal fun GroupImpact(before: GroupBook, after: GroupBook) {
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
