package com.ggervzsss.gasta.app.budget

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ggervzsss.gasta.app.Funds
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun AdjustPanel(
    model: GastaModel, home: Dashboard, add: Boolean, busy: Boolean, dismiss: () -> Unit,
) {
    var value by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var at by rememberSaveable { mutableStateOf<Long?>(null) }
    var transferring by rememberSaveable { mutableStateOf(false) }
    if (transferring) {
        TransferPanel(home, model, Funds(null, CASH), busy, { transferring = false },
            initial = BudgetAddition(value, note, at), saved = dismiss)
        return
    }
    val history = formHistory(model, home, HistoryKind.Adjustment, at)
    val kind = if (add) FlowKind.Increase else FlowKind.Decrease
    val hints = remember(history, kind) { history?.movements(CASH, null, kind) }
    val cents = value.cents()
    val result = cents?.let { runCatching { home.adjustedAvailable(it, add) } }
    val after = result?.getOrNull()
    Panel(if (add) "Add to budget" else "Decrease budget", dismiss) {
        ProtectSheetChanges(value.isNotEmpty() || note.isNotEmpty() || at != null)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                MoneyHero(if (add) R.drawable.art_deposit else R.drawable.art_withdraw,
                    "Available today", home.position.available)
            }
            MovementTime(home.today, at, model, "Adjustment time") { at = it }
        }
        if (add && home.position.accounts.any { !it.value.archived }) {
            OptionStrip(listOf("New cash", "From account"), 0) { if (it == 1 && !busy) transferring = true }
        }
        val problem = if (value.isBlank() || after != null) null else when (val error = result?.exceptionOrNull()) {
            is ArithmeticException -> "This amount is too large."
            is IllegalArgumentException -> error.message.orEmpty()
            else -> "Enter a peso amount with up to two decimal places."
        }
        GastaField("Amount", value, { value = it }, decimal = true, peso = true, problem = problem)
        MovementHints(hints, value, if (add) Long.MAX_VALUE - home.position.holdings else home.position.available,
            { value = it }, note, { note = it }, "Reason (optional)")
        if (!add) Text("This lowers your budget without adding an expense.", style = MaterialTheme.typography.bodySmall)
        MoneyTotal("Available after", after)
        Primary(if (add) "Add to budget" else "Decrease budget", after != null && !busy) {
            model.launchChecked {
                val action = External(CASH, requireNotNull(cents), kind)
                val item = model.entry(action, note, at ?: model.clock.millis())
                require(item.day == home.today) { "Choose a time in today’s budget day." }
                model.submit(home.command(add = listOf(item)), dismiss)
            }
        }
    }
}
