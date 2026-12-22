package com.ggervzsss.gasta.app.budget

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class Stage { Leftover, Fund }
private enum class Allocation(val label: String) { Carry("Carry over"), Save("Save all"), Split("Split") }
private data class Review(val plan: OpeningPlan, val request: Command, val depositOnly: Boolean)

private val shortDay = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)
internal fun displayDay(day: String): String = LocalDate.parse(day).format(shortDay)

@Composable
internal fun SetupPanel(model: GastaModel, home: Dashboard, busy: Boolean, dismiss: () -> Unit) {
    val balances = home.position
    val left = balances.pending.values.total()
    var originalDay by rememberSaveable { mutableStateOf(home.today) }
    var stage by rememberSaveable { mutableStateOf(if (left > 0) Stage.Leftover else Stage.Fund) }
    var allocation by rememberSaveable { mutableStateOf(Allocation.Carry) }
    var savings by rememberSaveable { mutableStateOf("") }
    var funding by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    var destination by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var review by remember { mutableStateOf<Review?>(null) }
    var completed by remember { mutableStateOf<Review?>(null) }
    var checking by remember { mutableStateOf(false) }
    val enabled = !busy && !checking
    completed?.let { receipt ->
        OpeningReceipt(receipt, balances, dismiss)
        return
    }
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
                stage = if (left > 0) Stage.Leftover else Stage.Fund
                review = null
            }
        }
        return
    }
    if (creating) {
        CreateAccountPanel(model, home, busy, { creating = false }) { id ->
            if (stage == Stage.Leftover) destination = id else source = id
            creating = false
        }
        return
    }
    review?.let { pending ->
        OpeningReview(pending, home, enabled, { review = null }) {
            model.submit(pending.request) { completed = pending }
        }
        return
    }
    val splitting = stage == Stage.Leftover && left > 0
    val save = if (left == 0L) 0L else when (allocation) {
        Allocation.Carry -> 0L
        Allocation.Save -> left
        Allocation.Split -> savings.cents()?.takeIf { it in 1 until left }
    }
    val fresh = if (splitting || funding.isBlank()) 0L else funding.cents()
    val result = if (save != null && fresh != null) runCatching {
        home.openingPlan(source.takeUnless { splitting }, fresh, destination, save)
    } else null
    val plan = result?.getOrNull()
    fun preview(plan: OpeningPlan, deposit: Boolean) {
        if (checking || busy) return
        checking = true
        model.launchChecked {
            try {
                val now = model.clock.instant()
                val zone = ZoneId.systemDefault()
                val command = if (deposit) home.saveLeftover(now, zone, requireNotNull(plan.saveTo), plan.savings)
                    else plan.command(home, now, zone)
                model.store.preview(command)
                review = Review(plan, command, deposit)
            } finally {
                checking = false
            }
        }
    }
    val close = { if (!splitting && left > 0) stage = Stage.Leftover else dismiss() }
    Panel(if (splitting) "Assign leftover" else "Start a budget", close) {
        if (splitting) {
            val days = balances.pending
            val caption = days.keys.singleOrNull()?.let { "Left from " + displayDay(it) } ?: "Left from earlier days"
            MoneyHero(R.drawable.art_transfer, caption, left)
            if (days.size > 1) days.toSortedMap().forEach { (day, value) -> Line(day, money(value)) }
            OptionStrip(Allocation.entries.map { it.label }, allocation.ordinal) { allocation = Allocation.entries[it] }
            if (allocation == Allocation.Split) {
                GastaField("Amount to save (₱)", savings, { savings = it }, decimal = true,
                    problem = if (savings.isNotEmpty() && save == null) "Save part of ${money(left)} and carry the rest." else null)
            }
            if (allocation != Allocation.Carry) {
                BalanceField("Save to", balances, destination, { destination = it }, create = { creating = true })
                HintText("Record the deposit after you move the money.")
            }
            if (plan != null) {
                Line("Carry into today", money(plan.carried))
                Line("Save to account", money(plan.savings))
            }
            Primary("Continue", enabled && plan != null) { stage = Stage.Fund }
            if (plan != null && plan.savings > 0L) {
                TextButton({ preview(plan, true) }, Modifier.fillMaxWidth(), enabled = enabled) {
                    Text("Save without starting today")
                }
            }
        } else {
            HintText(displayDay(home.today) + " · 4 AM Manila time")
            BalanceField("Fund today from", balances, source, { source = it }, nullOption = "New cash",
                create = { creating = true })
            val carrying = (save ?: left) < left
            Input(if (carrying) "Add to your carry-over (₱)" else "Amount for today (₱)", funding, { funding = it }, true)
            if (carrying) HintText("Leave blank to use only the carry-over.")
            if (funding.isBlank() && !carrying) HintText("Enter 0 to start a zero budget.")
            if (carrying && plan != null) Line("Carried over", money(plan.carried))
            if (plan != null) {
                plan.accountsAfter.forEach { (id, value) -> Line(balances.label(id) + " after", money(value)) }
                MoneyTotal("Available today", plan.available)
            }
            Primary("Review budget", enabled && plan != null && (funding.isNotBlank() || carrying)) {
                preview(requireNotNull(plan), false)
            }
            if (left > 0) TextButton(close, Modifier.fillMaxWidth()) { Text("Edit leftover") }
        }
        val failure = result?.exceptionOrNull()
        if (failure != null && !(splitting && destination == null)) {
            Text(if (failure is ArithmeticException) "This amount is too large." else failure.message.orEmpty(),
                color = MaterialTheme.colorScheme.error)
        } else if (fresh == null) Text("Use up to two decimal places.", color = MaterialTheme.colorScheme.error)
        if (checking) LoadingStatus("Checking balances")
    }
}

@Composable
private fun HintText(message: String) {
    Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun OpeningReview(review: Review, home: Dashboard, enabled: Boolean, back: () -> Unit, confirm: () -> Unit) {
    val balances = home.position
    val plan = review.plan
    val current = review.request.revision == home.cursor.revision
    Panel(if (review.depositOnly) "Save without starting" else "Review budget", back) {
        HintText(displayDay(home.today) + " · 4 AM Manila time")
        balances.pending.forEach { (day, value) -> Line("Left from " + displayDay(day), money(value)) }
        plan.saveTo?.let { Line("Save to " + balances.label(it), money(plan.savings)) }
        if (review.depositOnly) {
            Line("Left to assign", money(plan.carried))
            HintText("Today’s budget will stay unopened. You can assign the rest later.")
        } else {
            if (plan.carried > 0) Line("Carry into today", money(plan.carried))
            Line(plan.source?.let(balances::label) ?: "New cash", money(plan.amount))
            MoneyTotal("Available today", plan.available)
        }
        plan.accountsAfter.forEach { (id, value) -> Line(balances.label(id) + " after", money(value)) }
        if (plan.accountsAfter.isNotEmpty()) HintText("Gasta records these amounts. It won’t move money at your bank.")
        if (!current) Text("Balances changed. Check your amounts again.", color = MaterialTheme.colorScheme.error)
        Primary(if (review.depositOnly) "Confirm savings" else "Start budget", enabled && current, confirm)
        TextButton(back, Modifier.fillMaxWidth()) { Text("Keep editing") }
    }
}

@Composable
private fun OpeningReceipt(receipt: Review, balances: Position, dismiss: () -> Unit) {
    val plan = receipt.plan
    Panel(if (receipt.depositOnly) "Savings recorded" else "Budget started", dismiss) {
        if (receipt.depositOnly) MoneyHero(R.drawable.art_deposit, "Left to assign", plan.carried)
        else {
            MoneyHero(R.drawable.art_wallet, "Available today", plan.available)
            Line(plan.source?.let(balances::label) ?: "New cash", money(plan.amount))
            if (plan.carried > 0L) Line("Carried over", money(plan.carried))
        }
        plan.saveTo?.let { Line("Saved to " + balances.label(it), money(plan.savings)) }
        if (!receipt.depositOnly) HintText("Your next budget day begins at 4 AM Manila time.")
        Primary("Done", click = dismiss)
    }
}
