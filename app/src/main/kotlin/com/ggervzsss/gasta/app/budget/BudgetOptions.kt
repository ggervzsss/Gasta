package com.ggervzsss.gasta.app.budget

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.activity.all
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

private enum class Option { Main, Summary, Opening }

@Composable
internal fun BudgetPanel(
    model: GastaModel, home: Dashboard, busy: Boolean, dismiss: () -> Unit,
    reserve: () -> Unit, cancel: () -> Unit, setup: () -> Unit, activity: () -> Unit,
) {
    val pos = home.position
    if (!home.active) {
        Panel("Budget options", dismiss) {
            Primary("Set today’s budget", click = setup)
        }
        return
    }
    var section by rememberSaveable(home.today) { mutableStateOf(Option.Main) }
    var summary by remember(home.today, home.cursor.revision) { mutableStateOf<DailyCash?>(null) }
    LedgerRead(home.today, home.cursor.revision) {
        summary = dailyCash(home.today, model.store.all(Period(home.today, home.today)))
    }
    val data = summary
    val back = { section = Option.Main }
    val step = when {
        section == Option.Opening && data?.opening != null ->
            openingStep(home, model, requireNotNull(data.opening), busy, back, dismiss)
        section == Option.Summary -> PanelStep("Day summary", back, details = true) {
            MoneyHero(R.drawable.art_receipt, displayDay(home.today), pos.available)
            if (data == null) LoadingStatus("Reading daily activity")
            else {
                Line("Starting budget", money(data.startingFunds))
                Line("Carried over", money(data.carried))
                Line("Adjustments and transfers", money(data.adjustments))
                Line("Purchases from daily cash", money(-data.expenses))
                MoneyTotal("Daily cash", data.closingCash)
                Line("Set aside", money(pos.reserved))
                MoneyTotal("Available today", pos.available)
                Text("Purchases paid from other accounts don’t reduce daily cash.",
                    style = MaterialTheme.typography.bodySmall)
                ActionRow(R.drawable.art_menu_history, "Transaction log", onClick = activity)
            }
        }
        else -> PanelStep("Budget options") {
            MoneyHero(R.drawable.art_wallet, "Available today", pos.available)
            Line("Daily cash", money(pos.cash))
            if (pos.reserved > 0) Line("Less set aside", money(-pos.reserved))
            HorizontalDivider(color = LocalGastaColors.current.hairline)
            ActionRow(R.drawable.art_receipt, "Day summary", displayDay(home.today)) { section = Option.Summary }
            val count = pos.reserves.count { !it.value.released && it.value.cents > 0 }
            ActionRow(R.drawable.art_stack, "Set aside", when (count) {
                0 -> "Keep money for a specific expense"
                1 -> "1 purpose"
                else -> "$count purposes"
            }, money(pos.reserved).takeIf { count > 0 }, onClick = reserve)
            if (data == null) LoadingStatus("Reading starting budget")
            else if (data.opening != null) {
                ActionRow(R.drawable.art_deposit, "Edit starting budget", money(data.startingFunds) + " at opening") {
                    section = Option.Opening
                }
            }
            Text("Your budget day ends at 4 AM Manila time.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(cancel, Modifier.fillMaxWidth()) {
                Text("Cancel today’s budget", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    step.Show(dismiss)
}
