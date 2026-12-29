package com.ggervzsss.gasta.app.accounts

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
fun InterestPanel(id: String, account: Account, home: Dashboard, model: GastaModel, close: () -> Unit) {
    val today = bankDate(model.clock.millis())
    val through = today.minusDays(1).toString()
    val projection = remember(account, today) { runCatching { account.interest?.until(today, account.balance) } }
    val plan = projection.getOrNull()
    val busy by model.busy.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(if (account.interest == null) "Interest settings" else "Interest") }
    var actual by rememberSaveable { mutableStateOf("") }
    var review by remember { mutableStateOf<Pair<Command, Commit>?>(null) }
    fun save(action: Action) = model.submit(home.command(add = listOf(model.entry(action))), close)
    val back = {
        when {
            review != null -> review = null
            page != "Interest" && plan != null -> { actual = ""; page = "Interest" }
            else -> close()
        }
    }
    val pending = review
    Panel(if (pending != null) "Confirm bank credit" else page, close,
        stepBack = back.takeIf { pending != null || page != "Interest" && plan != null }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Illustration(R.drawable.art_interest)
            Column(Modifier.weight(1f)) {
                Text(account.name, style = MaterialTheme.typography.titleMedium)
                Text("Closing balances at midnight in Manila", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (projection.isFailure) {
            Text("Couldn’t calculate an estimate for this date. Check the device clock and account history.")
            return@Panel
        }
        when {
            pending != null && plan != null -> {
                val command = pending.first
                val credit = command.add.single().action as InterestCredit
                val amount = credit.actual
                val fresh = command.revision == home.cursor.revision && credit.through == through
                Line("Estimate through ${credit.through}", money(plan.estimate))
                Line("Bank credit", money(amount))
                Line("Difference", money(amount - plan.estimate))
                MoneyTotal("Balance after", pending.second.cursor.position.balance(id))
                if (!fresh) Text("The account or date changed. Review this credit again.", color = MaterialTheme.colorScheme.error)
                else Text(if (amount == 0L) "Clear this estimate without another deposit. Your account balance will stay the same."
                    else "Add this credit once and clear the estimate through $through.")
                Primary("Confirm reconciliation", fresh && !busy) { model.submit(command, close) }
                TextButton(back) { Text("Keep editing") }
            }
            page == "Interest settings" -> RateEditor(plan?.rates, !busy) {
                save(SetInterest(id, it, plan?.enabled ?: true))
            }
            plan != null -> {
                MoneyTotal("Estimate through $through", plan.estimate)
                Text("Estimates use the completed calendar day. Your daily budget changes at 4 AM.")
                plan.reconciled?.let { Line("Reconciled through", it) }
                if (page == "Bank credit") {
                    ProtectSheetChanges(actual.isNotEmpty())
                    Text("Enter the amount received, after withholding. Use zero if you already recorded the deposit.")
                    Input("Interest actually received (₱)", actual, { actual = it }, true)
                    TextButton({ actual = "0.00" }) { Text("Already recorded as a deposit") }
                    val cents = actual.cents()
                    if (cents != null) Line("Difference", money(cents - plan.estimate))
                    Primary("Review credit", cents != null && cents >= 0 && !busy) {
                        val credit = InterestCredit(id, through, requireNotNull(cents))
                        val command = home.command(add = listOf(model.entry(credit)), reason = "Reconcile bank credit")
                        model.launchChecked { review = command to model.store.preview(command) }
                    }
                } else {
                    val rates = plan.rates
                    Choice("Review rates", "${rates.first.decimal()}% up to ${money(rates.threshold)} · ${rates.excess.decimal()}% above") {
                        page = "Interest settings"
                    }
                    Line("Withholding", "${rates.withheld.decimal()}%")
                    Choice(if (plan.enabled) "Pause estimates" else "Resume estimates") {
                        if (!busy) save(SetInterest(id, plan.rates, !plan.enabled))
                    }
                    if (plan.reconciled != through) Primary("Reconcile bank credit", !busy) { page = "Bank credit" }
                    else Text("This period has already been reconciled.")
                }
            }
        }
    }
}

@Composable
private fun RateEditor(rates: RateTiers?, enabled: Boolean, save: (RateTiers) -> Unit) {
    var first by rememberSaveable { mutableStateOf(rates?.first?.decimal().orEmpty()) }
    var threshold by rememberSaveable { mutableStateOf(rates?.threshold?.decimal().orEmpty()) }
    var excess by rememberSaveable { mutableStateOf(rates?.excess?.decimal().orEmpty()) }
    var withheld by rememberSaveable { mutableStateOf(rates?.withheld?.decimal().orEmpty()) }
    ProtectSheetChanges(first != rates?.first?.decimal().orEmpty() || threshold != rates?.threshold?.decimal().orEmpty() ||
        excess != rates?.excess?.decimal().orEmpty() || withheld != rates?.withheld?.decimal().orEmpty())
    Text("Use the terms from your bank. For a single rate, enter it in both rate fields. Only confirmed credits affect your balance.")
    Input("Annual rate (%)", first, { first = it }, true)
    Input("First tier limit (₱)", threshold, { threshold = it }, true)
    Input("Rate on excess (%)", excess, { excess = it }, true)
    Input("Withholding (%)", withheld, { withheld = it }, true)
    val tier = RateTiers(first.cents() ?: -1, threshold.cents() ?: -1, excess.cents() ?: -1, withheld.cents() ?: -1)
    val valid = runCatching { tier.validate() }.isSuccess
    Text("Use percentages from 0 to 100 and a positive tier limit.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Primary("Use these rates from today", enabled && valid) { save(tier) }
}
