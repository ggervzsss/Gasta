package com.ggervzsss.gasta.app.history

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.budget.ChangedBalances
import com.ggervzsss.gasta.app.budget.ClosedDayPanel
import com.ggervzsss.gasta.app.budget.MovementTime
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.activity.HIDDEN
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate

@Composable
internal fun DayTotals(summary: HistoryMoney, masked: Boolean, open: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    fun value(cents: Long) = if (masked) HIDDEN else money(cents)
    Surface(open, Modifier.fillMaxWidth(), color = colors.surface, contentColor = colors.onSurface) {
        Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            @Composable fun pair(label: String, amount: String) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    Text(amount, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                }
            }
            pair("My spending", value(summary.spent))
            pair("Budget left", if (summary.cash.opening != null) value(summary.cash.closingCash) else "—")
            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(18.dp), tint = colors.primary)
        }
    }
}

@Composable
internal fun HistoryDaySummary(
    caption: String, summary: HistoryMoney, masked: Boolean, openingLabel: String, close: () -> Unit, adjust: () -> Unit,
) {
    val cash = summary.cash
    fun value(cents: Long) = if (masked) HIDDEN else money(cents)
    Panel("Day summary", close, details = true) {
        Text(caption, style = MaterialTheme.typography.titleMedium)
        Line("Daily budget", if (cash.opening == null) "Not recorded" else value(cash.startingFunds))
        Line("Carry-over", value(cash.carried))
        Line("Budget adjustments", value(summary.adjustments))
        if (summary.moved != 0L) Line("Transfers", value(summary.moved))
        Line("Paid from budget", value(-cash.expenses))
        if (summary.refunded != 0L) Line("Budget credits", value(summary.refunded))
        if (summary.other != 0L) Line("Other cash changes", value(summary.other))
        HorizontalDivider(color = LocalGastaColors.current.hairline)
        Line("Budget left", if (cash.opening == null) "—" else value(cash.closingCash))
        Line("My spending", value(summary.spent))
        Text("Includes your share across all accounts and the daily budget. Transfers and budget changes are excluded.",
            style = MaterialTheme.typography.bodySmall)
        if (!masked) Primary(if (cash.opening == null) openingLabel else "Adjust budget", click = adjust)
    }
}

@Composable
internal fun HistoryAdjustment(home: Dashboard, model: GastaModel, day: String, close: () -> Unit) {
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var amount by rememberSaveable { mutableStateOf("") }
    var destination by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var at by rememberSaveable {
        mutableLongStateOf(if (day == home.today) model.clock.millis() else LocalDate.parse(day)
            .atTime(18, 0).atZone(MANILA).toInstant().toEpochMilli())
    }
    var allocation by remember { mutableStateOf<ClosedDayChange?>(null) }
    var preview by remember { mutableStateOf<Pair<Command, Commit>?>(null) }
    var checking by remember { mutableStateOf(false) }
    val busy by model.busy.collectAsStateWithLifecycle()
    fun stage(command: Command) {
        if (checking) return
        checking = true
        model.launchChecked {
            try { preview = command to model.store.preview(command) } finally { checking = false }
        }
    }
    val result = preview
    if (result != null) {
        val (command, commit) = result
        Panel("Review entry", { preview = null }) {
            val first = command.add.first()
            val revised = commit.changed.single { it.entry.id == first.id }
            Line("Budget day", first.day)
            Line("Change to budget", money(revised.effect.changes[CASH] ?: 0L))
            (first.action as? Move)?.let { Line("Transfer to", home.position.label(it.destination)) }
            if (first.note.isNotBlank()) Line("Note", first.note)
            ChangedBalances(home, commit)
            Primary("Confirm adjustment", !busy && command.revision == home.cursor.revision) {
                model.submit(command, close)
            }
            TextButton({ preview = null }) { Text("Keep editing") }
        }
        return
    }
    val required = allocation
    if (required != null) {
        ClosedDayPanel(model, home, required, { allocation = null }) { allocation = null; preview = it }
        return
    }
    Panel("Adjust budget", close) {
        Text("Budget day · $day")
        OptionStrip(listOf("Add", "Decrease", "Transfer"), mode) { mode = it }
        GastaField("Amount", amount, { amount = it }, decimal = true, peso = true)
        if (mode == 2) BalanceField("Transfer budget to", home.position, destination, { destination = it })
        MovementTime(day, at, model, "Adjustment time") { at = it }
        Input("Note (optional)", note, { note = it })
        val cents = amount.cents() ?: 0L
        val direct = day == home.today && mode != 2
        val after = if (direct) runCatching { home.adjustedAvailable(cents, mode == 0) }.getOrNull() else null
        if (after != null) Line("Available after", money(after))
        else if (direct && cents > 0L) Text("Check the amount against your available budget.", color = MaterialTheme.colorScheme.error)
        Primary(if (direct) "Update budget" else "Review entry",
            !busy && !checking && cents > 0 && (!direct || after != null) && (mode != 2 || destination != null)) {
            val action = when (mode) {
                0 -> External(CASH, cents, FlowKind.Increase)
                1 -> External(CASH, cents, FlowKind.Decrease)
                else -> Move(mapOf(CASH to cents), requireNotNull(destination))
            }
            val item = model.entry(action, note.trim(), at)
            val command = home.command(add = listOf(item), reason = "Adjust budget for $day")
            if (direct) {
                model.submit(command, close)
                return@Primary
            }
            val change = home.closedChange(command, null)
            if (change != null && (change.needed > 0 || change.allocate > 0)) allocation = change
            else stage(command)
        }
    }
}
