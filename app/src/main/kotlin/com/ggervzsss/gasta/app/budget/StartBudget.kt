package com.ggervzsss.gasta.app.budget

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class Allocation(val label: String) { Carry("Carry over"), Save("Save all"), Split("Split") }

private val shortDay = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)
internal fun displayDay(day: String): String = LocalDate.parse(day).format(shortDay)

@Composable
internal fun SetupPanel(model: GastaModel, home: Dashboard, busy: Boolean, dismiss: () -> Unit) {
    if (home.active) {
        Panel("Budget already open", dismiss) {
            MoneyHero(R.drawable.art_wallet, "Available today", home.position.available)
            Primary("Done", click = dismiss)
        }
    } else Panel("Start a budget", dismiss) {
        StartBudget(model, home, busy, dismiss)
    }
}

@Composable
internal fun StartBudget(model: GastaModel, home: Dashboard, busy: Boolean, dismiss: () -> Unit = {}) {
    val focus = LocalFocusManager.current
    BudgetForm(home, busy, start = { plan ->
        focus.clearFocus()
        model.launchChecked {
            model.submit(plan.command(home, model.clock.instant(), ZoneId.systemDefault()), dismiss)
        }
    }, deposit = { account, amount ->
        focus.clearFocus()
        model.launchChecked {
            model.submit(home.saveLeftover(model.clock.instant(), ZoneId.systemDefault(), account, amount), dismiss)
        }
    })
}

/** Shared by the Home card and entry points that need to stay on their own screen. */
@Composable
internal fun BudgetForm(home: Dashboard, busy: Boolean, start: (OpeningPlan) -> Unit, deposit: (String, Long) -> Unit) {
    val balances = home.position
    val left = balances.pending.values.total()
    var originalDay by rememberSaveable { mutableStateOf(home.today) }
    var allocation by rememberSaveable { mutableStateOf(Allocation.Carry) }
    var savings by rememberSaveable { mutableStateOf("") }
    var funding by rememberSaveable { mutableStateOf("") }
    var destination by rememberSaveable { mutableStateOf<String?>(null) }
    if (originalDay != home.today) {
        Text("It’s now ${displayDay(home.today)}. Review the amount before starting.")
        Primary("Review today") {
            originalDay = home.today
            allocation = Allocation.Carry
            savings = ""
            destination = null
        }
        return
    }
    val save = if (left == 0L) 0L else when (allocation) {
        Allocation.Carry -> 0L
        Allocation.Save -> left
        Allocation.Split -> savings.cents()?.takeIf { it in 1 until left }
    }
    val calculation = remember(funding) { runCatching { calculate(funding) } }
    val fresh = if (funding.isBlank()) 0L else calculation.getOrNull()?.cents
    val result = if (save != null && fresh != null) runCatching {
        home.openingPlan(null, fresh, destination, save)
    } else null
    val plan = result?.getOrNull()
    val carrying = (save ?: left) < left
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GastaField(if (carrying) "Add to your carry-over (₱)" else "Amount for today (₱)",
            funding, { if (it.length <= 128) funding = it }, decimal = true,
            problem = if (fresh == null) calculation.exceptionOrNull()?.message else null,
            trailing = if (funding.isEmpty()) null else ({
                IconButton({ funding = "" }) { Icon(painterResource(R.drawable.ic_close), "Clear amount") }
            }))
        OptionStrip(shortcuts.map { "₱$it" }, shortcuts.indexOfFirst { it * 100L == fresh }) {
            funding = shortcuts[it].toString()
        }
        if (left > 0) {
            val days = balances.pending
            val caption = days.keys.singleOrNull()?.let { "Left from " + displayDay(it) } ?: "Left from earlier days"
            Line(caption, money(left))
            if (days.size > 1) days.toSortedMap().forEach { (day, value) -> Line(day, money(value)) }
            OptionStrip(Allocation.entries.map { it.label }, allocation.ordinal) { allocation = Allocation.entries[it] }
            if (allocation == Allocation.Split) {
                GastaField("Amount to save (₱)", savings, { savings = it }, decimal = true,
                    problem = if (savings.isNotEmpty() && save == null) "Save part of ${money(left)} and carry the rest." else null)
            }
            if (allocation != Allocation.Carry) {
                if (balances.accounts.values.any { !it.archived }) {
                    BalanceField("Save to", balances, destination, { destination = it })
                    HintText("Record the deposit after you move the money.")
                } else HintText("Add an account in Accounts to save leftover money.")
            }
            if (allocation == Allocation.Split && save != null) Line("Carry into today", money(left - save))
        }
        if (plan != null && (left > 0 || funding.any { it in "+-−*/×÷" })) {
            plan.accountsAfter.forEach { (id, value) -> Line(balances.label(id) + " after", money(value)) }
            MoneyTotal("Available today", plan.available)
        }
        val failure = result?.exceptionOrNull()
        if (failure != null && !(save != 0L && destination == null)) {
            Text(if (failure is ArithmeticException) "This amount is too large." else failure.message.orEmpty(),
                color = MaterialTheme.colorScheme.error)
        }
        Primary("Set budget", !busy && plan != null && (funding.isNotBlank() || carrying)) {
            start(requireNotNull(plan))
        }
        if (save != null && save > 0L && destination != null && funding.isBlank() && plan != null) {
            TextButton({ deposit(requireNotNull(destination), save) }, Modifier.fillMaxWidth(), enabled = !busy) {
                Text("Save without starting today")
            }
        }
    }
}

private val shortcuts = listOf(100, 150, 200, 250)

@Composable
private fun HintText(message: String) {
    Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
