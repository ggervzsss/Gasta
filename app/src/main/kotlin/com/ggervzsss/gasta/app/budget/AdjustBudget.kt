package com.ggervzsss.gasta.app.budget

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun AdjustPanel(
    model: GastaModel, home: Dashboard, add: Boolean, busy: Boolean, dismiss: () -> Unit,
    transfer: () -> Unit, receipt: (String) -> Unit,
) {
    var value by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var at by rememberSaveable { mutableStateOf<Long?>(null) }
    var review by remember { mutableStateOf<MovementReview?>(null) }
    var checking by remember { mutableStateOf(false) }
    review?.let {
        ReviewMovement(it, home, model, busy, { review = null }, dismiss, receipt)
        return
    }
    val cents = value.cents()
    val result = cents?.let { runCatching { home.adjustedAvailable(it, add) } }
    val after = result?.getOrNull()
    Panel(if (add) "Add to budget" else "Decrease budget", dismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                MoneyHero(if (add) R.drawable.art_deposit else R.drawable.art_withdraw,
                    "Available today", home.position.available)
            }
            MovementTime(home.today, at, model, "Adjustment time") { at = it }
        }
        if (add && home.position.accounts.any { !it.value.archived }) {
            OptionStrip(listOf("New cash", "From account"), 0) { if (it == 1) transfer() }
        }
        GastaField("Amount", value, { value = it }, decimal = true, peso = true)
        Input("Reason (optional)", note, { note = it })
        if (!add) Text("This lowers your budget without adding an expense.", style = MaterialTheme.typography.bodySmall)
        if (value.isNotBlank() && after == null) {
            val error = result?.exceptionOrNull()
            Text(when (error) {
                is ArithmeticException -> "This amount is too large."
                is IllegalArgumentException -> error.message.orEmpty()
                else -> "Enter a peso amount with up to two decimal places."
            }, color = MaterialTheme.colorScheme.error)
        }
        MoneyTotal("Available after", after ?: home.position.available)
        Primary("Review change", after != null && !busy && !checking) {
            if (checking) return@Primary
            checking = true
            model.launchChecked {
                try {
                    val action = External(CASH, requireNotNull(cents), if (add) FlowKind.Increase else FlowKind.Decrease)
                    val item = model.entry(action, note, at ?: model.clock.millis())
                    require(item.day == home.today) { "Choose a time in today’s budget day." }
                    val command = home.command(add = listOf(item))
                    review = MovementReview(command, model.store.preview(command))
                } finally { checking = false }
            }
        }
    }
}
