package com.ggervzsss.gasta.app

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.ggervzsss.gasta.app.home.title
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun RevisedEntry(position: Position,entry: Entry) {
    Text(Posted(entry,0,Effect()).title(position))
    Line("Budget day",entry.day)
    when (val a = entry.action) {
        is Purchase -> {
            Line("Receipt",money(a.cents))
            Line("Personal spending",money(a.personal))
            Line("Category",a.categorySnapshot?.name ?: position.catalog.category(a.category)?.name ?: "General")
            a.sources.forEach { (key,amount) -> Line(position.label(key),money(amount)) }
            a.borrowed.forEach { Line("Borrowed from " + it.person,money(it.cents)) }
            a.advanced.forEach { Line("Advanced to " + it.person,money(it.cents)) }
            a.contributions.forEach { Line("Contributed by " + it.person,money(it.cents)) }
        }
        is Repay -> {
            Line("Principal",money(a.principal))
            Line("Interest",money(a.interest))
        }
        is Move -> a.sources.forEach { (id,value) -> Line(position.label(id) + " → " + position.label(a.destination),money(value)) }
        is Claim -> Line("From " + a.fromDay,money(a.cents))
        is External -> Line(position.label(a.account),money(a.cents))
        is Refund -> Line("Received",money(a.cents))
        is Loan -> Line("Principal",money(a.cents))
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
