package com.ggervzsss.gasta.app.budget

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.entry.TimePanel
import com.ggervzsss.gasta.app.entry.Timestamp
import com.ggervzsss.gasta.app.presets.timeLabel
import com.ggervzsss.gasta.ledger.*

internal data class MovementReview(val command: Command, val result: Commit) {
    val item = command.add.first { it.action !is Claim }
}

@Composable
internal fun MovementTime(day: String, time: Long?, model: GastaModel, label: String, select: (Long) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Timestamp(timeLabel(time)) { choosing = true }
    if (choosing) {
        val now = model.clock.millis()
        TimePanel(time ?: now, now, { choosing = false }, label, day) { select(it); choosing = false }
    }
}

@Composable
internal fun ReviewMovement(
    review: MovementReview, home: Dashboard, model: GastaModel, busy: Boolean,
    back: () -> Unit, dismiss: () -> Unit, receipt: (String) -> Unit,
) {
    val item = review.item
    val action = item.action
    val movement = action is Move || action is Start || (action as? External)?.kind == FlowKind.OutsideTransfer
    var saved by rememberSaveable(item.id) { mutableStateOf(false) }
    val fresh = review.command.revision == home.cursor.revision && review.command.today == home.today
    val before = home.position
    val after = review.result.cursor.position.on(review.command.today)
    val from = when (action) {
        is Start -> action.sources
        is Move -> action.sources
        is External -> mapOf(action.account to action.cents)
        else -> error("Unsupported movement")
    }
    val to = when (action) {
        is Start -> CASH
        is Move -> action.destination
        else -> null
    }
    val increase = (action as? External)?.kind == FlowKind.Increase
    val addsCash = to == CASH || increase
    val label = when {
        action is Start -> "Start budget"
        movement -> "Record transfer"
        increase -> "Add to budget"
        else -> "Decrease budget"
    }
    val heading = when {
        saved -> if (movement) "Transfer recorded" else "Budget updated"
        movement -> "Review transfer"
        else -> "Review entry"
    }
    Panel(heading, if (saved) dismiss else back) {
        val palette = LocalGastaColors.current
        val amount = from.values.total()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Illustration(when {
                movement -> R.drawable.art_transfer
                increase -> R.drawable.art_deposit
                else -> R.drawable.art_withdraw
            }, 48.dp)
            Column(Modifier.weight(1f)) {
                Text(when {
                    movement -> "To " + (to?.let(before::label) ?: "Outside Gasta")
                    increase -> "Budget increase"
                    else -> "Budget decrease"
                }, style = MaterialTheme.typography.titleSmall)
                val debit = !addsCash && (CASH in from || to == null)
                Text(when {
                    debit -> money(-amount)
                    addsCash -> "+" + money(amount)
                    else -> money(amount)
                }, style = MaterialTheme.typography.headlineMedium,
                    color = if (debit) palette.debit else palette.amount)
            }
        }
        Line("Time", timeLabel(item.at))
        if (movement) from.forEach { (key, cents) -> Line("From " + before.label(key), money(cents)) }
        if (item.note.isNotBlank()) Line("Note", item.note)
        if (!saved && fresh) ChangedBalances(home, review.result)
        else if (saved) {
            if (addsCash || CASH in from) MoneyTotal("Available after", after.available)
            to?.takeUnless { it == CASH }?.let { Line(after.label(it) + " after", money(after.balance(it))) }
        }
        if (!saved && !fresh) Text("The budget or balances changed. Check the transfer again.",
            color = MaterialTheme.colorScheme.error)
        if (saved) {
            Primary("Done", click = dismiss)
            TextButton({ receipt(item.id) }, Modifier.fillMaxWidth()) { Text("View receipt") }
        } else {
            Text(if (movement) "Gasta records money you’ve already moved. It can’t send money."
            else "Budget adjustments don’t count as expenses.", style = MaterialTheme.typography.bodySmall)
            Primary(label, fresh && !busy) { model.submit(review.command) { saved = true } }
            TextButton(back, Modifier.fillMaxWidth()) { Text("Keep editing") }
        }
    }
}
