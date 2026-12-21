package com.ggervzsss.gasta.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId


@Composable
fun InterestPanel(id: String, account: Account, home: Dashboard, model: GastaModel, close: () -> Unit) {
    val today = bankDate(model.clock.millis())
    val plan = account.interest?.let { runCatching { it.until(today,account.balance) }.getOrNull() }
    val rates = plan?.rates
    var first by rememberSaveable { mutableStateOf(rates?.first?.decimal().orEmpty()) }
    var threshold by rememberSaveable { mutableStateOf(rates?.threshold?.decimal().orEmpty()) }
    var excess by rememberSaveable { mutableStateOf(rates?.excess?.decimal().orEmpty()) }
    var withheld by rememberSaveable { mutableStateOf(rates?.withheld?.decimal().orEmpty()) }
    var actual by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf(false) }
    var configure by rememberSaveable { mutableStateOf(plan == null) }
    fun save(a: Action) = model.submit(home.command(add = listOf(model.entry(a))),close)
    Panel("Interest · " + account.name, close) {
        Text("Estimates use the previous closing balance at midnight in Manila, with 365 or 366 days per year. Only confirmed credits change the account.")
        if (plan != null) {
            val through = today.minusDays(1).toString()
            Line("Estimate through $through", money(plan.estimate))
            plan.reconciled?.let { Line("Reconciled through",it) }
            Choice(if (plan.enabled) "Pause estimates" else "Resume estimates") {
                save(SetInterest(id,plan.rates,!plan.enabled))
            }
            Choice(if (configure) "Hide rates" else "Review rates") { configure = !configure }
            if (!configure && plan.reconciled != through) {
                Input("Interest actually received (₱)", actual, { actual = it; confirm = false }, true)
                val cents = actual.cents()
                if (cents != null) {
                    Line("Difference", money(cents - plan.estimate))
                    if (confirm) Text("Credit ${money(cents)} and clear the estimate through $through. Enter zero if already recorded as a deposit.")
                    Primary(if (confirm) "Confirm reconciliation" else "Review credit") {
                        if (confirm) save(InterestCredit(id,through,cents)) else confirm = true
                    }
                }
            }
        }
        if (configure) {
            Text("Enter the terms shown by your bank. A single rate can be entered for both tiers. No rates are downloaded.")
            Input("Annual rate (%)",first,{ first = it },true)
            Input("First tier limit (₱)",threshold,{ threshold = it },true)
            Input("Rate on excess (%)",excess,{ excess = it },true)
            Input("Withholding (%)",withheld,{ withheld = it },true)
            val tier = RateTiers(first.cents() ?: -1,threshold.cents() ?: -1,excess.cents() ?: -1,withheld.cents() ?: -1)
            Primary("Use these rates from today",runCatching { tier.validate() }.isSuccess) {
                save(SetInterest(id,tier,plan?.enabled ?: true))
            }
        }
    }
}
