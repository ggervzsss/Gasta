package com.ggervzsss.gasta.app.budget

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class AccountSlot { Source, Destination }
private enum class Allocation(val label: String) { Carry("Carry over"), Save("Save all"), Split("Split") }

private val shortDay = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)
internal fun displayDay(day: String): String = LocalDate.parse(day).format(shortDay)

@Composable
internal fun SetupPanel(model: GastaModel, home: Dashboard, busy: Boolean, dismiss: () -> Unit) {
    val balances = home.position
    val left = balances.pending.values.total()
    var originalDay by rememberSaveable { mutableStateOf(home.today) }
    var allocation by rememberSaveable { mutableStateOf(Allocation.Carry) }
    var savings by rememberSaveable { mutableStateOf("") }
    var funding by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    var destination by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf<AccountSlot?>(null) }
    if (home.active) {
        Panel("Budget already open", dismiss) {
            MoneyHero(R.drawable.art_wallet, "Available today", balances.available)
            Primary("Done", click = dismiss)
        }
        return
    }
    if (originalDay != home.today) {
        Panel("The budget day changed", dismiss) {
            Text("Your amounts are still here. Review the money left to assign for ${displayDay(home.today)}.")
            Primary("Review today") {
                originalDay = home.today
                allocation = Allocation.Carry
                savings = ""
            }
        }
        return
    }
    creating?.let { slot ->
        CreateAccountPanel(model, home, busy, { creating = null }) { id ->
            if (slot == AccountSlot.Destination) destination = id else source = id
            creating = null
        }
        return
    }
    val save = if (left == 0L) 0L else when (allocation) {
        Allocation.Carry -> 0L
        Allocation.Save -> left
        Allocation.Split -> savings.cents()?.takeIf { it in 1 until left }
    }
    val fresh = if (funding.isBlank()) 0L else funding.cents()
    val result = if (save != null && fresh != null) runCatching {
        home.openingPlan(source, fresh, destination, save)
    } else null
    val plan = result?.getOrNull()
    val carrying = (save ?: left) < left
    Panel("Start a budget", dismiss) {
        HintText(displayDay(home.today) + " · 4 AM Manila time")
        Input(if (carrying) "Add to your carry-over (₱)" else "Amount for today (₱)", funding, { funding = it }, true)
        if (funding.isBlank()) HintText(if (carrying) "Leave blank to use only the carry-over." else "Enter 0 to start a zero budget.")
        BalanceField("Fund today from", balances, source, { source = it }, nullOption = "New cash",
            create = { creating = AccountSlot.Source })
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
                BalanceField("Save to", balances, destination, { destination = it }, create = { creating = AccountSlot.Destination })
                HintText("Record the deposit after you move the money.")
            }
            if (allocation == Allocation.Split && save != null) Line("Carry into today", money(left - save))
        }
        if (plan != null) {
            plan.accountsAfter.forEach { (id, value) -> Line(balances.label(id) + " after", money(value)) }
            MoneyTotal("Available today", plan.available)
        }
        val failure = result?.exceptionOrNull()
        if (failure != null && !(save != 0L && destination == null)) {
            Text(if (failure is ArithmeticException) "This amount is too large." else failure.message.orEmpty(),
                color = MaterialTheme.colorScheme.error)
        } else if (fresh == null) Text("Use up to two decimal places.", color = MaterialTheme.colorScheme.error)
        Primary("Start budget", !busy && plan != null && (funding.isNotBlank() || carrying)) {
            model.launchChecked {
                val request = requireNotNull(plan).command(home, model.clock.instant(), ZoneId.systemDefault())
                model.submit(request, dismiss)
            }
        }
        if (save != null && save > 0L && destination != null && funding.isBlank()) {
            TextButton({
                model.launchChecked {
                    model.submit(home.saveLeftover(model.clock.instant(), ZoneId.systemDefault(),
                        requireNotNull(destination), save), dismiss)
                }
            }, Modifier.fillMaxWidth(), enabled = !busy) { Text("Save without starting today") }
        }
    }
}

@Composable
private fun HintText(message: String) {
    Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
