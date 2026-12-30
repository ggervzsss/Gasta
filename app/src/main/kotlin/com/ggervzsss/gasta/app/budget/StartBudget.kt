package com.ggervzsss.gasta.app.budget

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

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
    val history = formHistory(model, home, HistoryKind.Opening)
    val usual = remember(history) { history?.usualOpening() }
    BudgetForm(home, busy, usual = usual, start = { plan ->
        focus.clearFocus()
        model.launchChecked {
            model.submit(plan.command(home, model.clock.instant(), ZoneId.systemDefault()), dismiss)
        }
    })
}

/** Shared by the Home card and entry points that need to stay on their own screen. */
@Composable
internal fun BudgetForm(home: Dashboard, busy: Boolean, start: (OpeningPlan) -> Unit, usual: Long? = null) {
    val balances = home.position
    val left = balances.pending.values.total()
    var originalDay by rememberSaveable { mutableStateOf(home.today) }
    var funding by rememberSaveable { mutableStateOf("") }
    ProtectSheetChanges(funding.isNotEmpty())
    if (originalDay != home.today) {
        Text("It’s now ${displayDay(home.today)}. Review the amount before starting.")
        Primary("Review today") {
            originalDay = home.today
        }
        return
    }
    val calculation = remember(funding) { runCatching { calculate(funding) } }
    val fresh = if (funding.isBlank()) 0L else calculation.getOrNull()?.cents
    val result = fresh?.let { runCatching { home.openingPlan(it) } }
    val plan = result?.getOrNull()
    val carrying = left > 0
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GastaField(if (carrying) "Add to your carry-over (₱)" else "Amount for today (₱)",
            funding, { if (it.length <= 128) funding = it }, decimal = true,
            problem = if (fresh == null) calculation.exceptionOrNull()?.message else null,
            trailing = if (funding.isEmpty()) null else ({
                IconButton({ funding = "" }) { Icon(painterResource(R.drawable.ic_close), "Clear amount") }
            }))
        OptionStrip(shortcuts.map { "₱$it" }, shortcuts.indexOfFirst { it * 100L == fresh },
            suggested = shortcuts.indexOfFirst { funding.isEmpty() && it * 100L == usual }) {
            funding = shortcuts[it].toString()
        }
        if (left > 0) {
            val days = balances.pending
            val caption = days.keys.singleOrNull()?.let { "Left from " + displayDay(it) } ?: "Left from earlier days"
            Line(caption, money(left))
            if (days.size > 1) days.toSortedMap().forEach { (day, value) -> Line(day, money(value)) }
        }
        if (plan != null && (left > 0 || funding.any { it in "+-−*/×÷" })) {
            MoneyTotal("Available today", plan.available)
        }
        val failure = result?.exceptionOrNull()
        if (failure != null) {
            Text(if (failure is ArithmeticException) "This amount is too large." else failure.message.orEmpty(),
                color = MaterialTheme.colorScheme.error)
        }
        Primary("Set budget", !busy && plan != null && (funding.isNotBlank() || carrying)) {
            start(requireNotNull(plan))
        }
    }
}

private val shortcuts = listOf(100, 150, 200, 250)
