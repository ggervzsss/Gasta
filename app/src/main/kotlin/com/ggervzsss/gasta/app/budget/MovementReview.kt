package com.ggervzsss.gasta.app.budget

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.design.TimePanel
import com.ggervzsss.gasta.app.entry.Timestamp
import com.ggervzsss.gasta.app.design.timeLabel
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
internal fun movementReviewStep(
    review: MovementReview, home: Dashboard, model: GastaModel, busy: Boolean,
    back: () -> Unit, dismiss: () -> Unit,
): PanelStep {
    val item = review.item
    val action = item.action
    val fresh = review.command.revision == home.cursor.revision && review.command.today == home.today
    val before = home.position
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
    val addsCash = to == CASH
    val label = if (action is Start) "Start budget" else "Record transfer"
    return PanelStep("Review transfer", back) {
        val palette = LocalGastaColors.current
        val amount = from.values.total()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Illustration(R.drawable.art_transfer, size = 48.dp)
            Column(Modifier.weight(1f)) {
                Text("To " + (to?.let(before::label) ?: "Outside Gasta"), style = MaterialTheme.typography.titleSmall)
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
        from.forEach { (key, cents) -> Line("From " + before.label(key), money(cents)) }
        if (item.note.isNotBlank()) Line("Note", item.note)
        if (fresh) ChangedBalances(home, review.result)
        else Text("The budget or balances changed. Check the transfer again.", color = MaterialTheme.colorScheme.error)
        Text("Gasta records money you’ve already moved. It can’t send money.", style = MaterialTheme.typography.bodySmall)
        Primary(label, fresh && !busy) { model.submit(review.command, dismiss) }
        TextButton(back, Modifier.fillMaxWidth()) { Text("Keep editing") }
    }
}
