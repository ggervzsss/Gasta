package com.ggervzsss.gasta.app.budget

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.app.presets.*
import com.ggervzsss.gasta.ledger.*

private enum class Mode(val label: String) { TopUp("Top up"), ReleaseMoney("Release"), Spend("Spend") }

@Composable
internal fun SetAsideScreen(
    home: Dashboard, model: GastaModel, busy: Boolean, back: () -> Unit,
    start: () -> Unit, buy: (QuickExpense) -> Unit,
) {
    val pos = home.position
    var choosing by rememberSaveable(home.today) { mutableStateOf(false) }
    var creating by rememberSaveable(home.today) { mutableStateOf(false) }
    var selected by rememberSaveable(home.today) { mutableStateOf<String?>(null) }
    var preset by rememberSaveable(home.today) { mutableStateOf<String?>(null) }
    val items = remember(pos) { pos.setAsideItems() }
    val close = { choosing = false; creating = false; selected = null; preset = null }
    Page("Set aside", back, action = {
        if (home.active) TextButton({ choosing = true }, Modifier.guide(Tour.Reserve)) { Text("+ New") }
    }) {
        if (!home.active) {
            StatusMessage(R.drawable.art_wallet, "Start a budget first", "Set aside money from your available daily cash.")
            Primary("Start budget", click = start)
            return@Page
        }
        MoneyHero(R.drawable.art_wallet, "Set aside today", pos.reserved)
        Line("Daily cash", money(pos.cash))
        Line("Available today", money(pos.available))
        if (items.isEmpty()) {
            StatusMessage(R.drawable.art_stack, "Nothing set aside", "Keep money ready for a preset or another purpose.")
            Primary("Choose a purpose") { choosing = true }
        }
        for ((linked, group) in items.sortedBy { it.preset == null }.groupBy { it.preset != null }) {
            Text(if (linked) "Quick Add" else "Other purposes", style = MaterialTheme.typography.titleMedium)
            for (item in group) {
                val detail = when {
                    item.preset != null -> usesLabel(requireNotNull(item.uses), requireNotNull(item.extra))
                    item.reserve.preset != null -> "Preset removed"
                    else -> "Custom purpose"
                }
                ActionRow(catalogIcon(item.preset?.icon), item.name, detail, money(item.reserve.cents)) {
                    selected = item.id
                }
            }
        }
        Hint("At 4 AM Manila time, unused money returns to the balance you can carry over.")
    }
    if (!home.active) return
    val existing = items.find { it.id == selected }
    if (choosing) Panel("Choose a purpose", close) {
        ActionRow(R.drawable.art_receipt, "Custom purpose", "Choose a name and amount") {
            choosing = false
            creating = true
        }
        val history = formHistory(model, home, HistoryKind.Reserve)
        val usual = remember(history) { history?.reservedPresets().orEmpty() }
        val options = pos.catalog.presets.filterNot { pos.catalog.isArchived(it.category) }
        if (options.isNotEmpty()) Text("Quick Add presets", style = MaterialTheme.typography.titleMedium)
        options.forEach { p ->
            val current = items.find { it.preset?.id == p.id }
            ActionRow(catalogIcon(p.icon), p.name, current?.let { money(it.reserve.cents) + " set aside" }
                ?: if (p.id in usual) "Frequently set aside" else "",
                money(p.cents)) {
                choosing = false
                if (current != null) selected = current.id
                else { creating = true; preset = p.id }
            }
        }
    }
    val linked = pos.catalog.presets.find { it.id == preset && !pos.catalog.isArchived(it.category) }
    when {
        (creating && preset != null && linked == null) || (selected != null && existing == null) ->
            Panel("Money changed", close) {
                Text("This preset or reserve is no longer available. Check the current list.")
                Primary("Done", click = close)
            }
        creating || existing != null -> ReserveEditor(pos, existing, existing?.preset ?: linked, busy, close, buy) { plan ->
            model.submit(home.command(add = listOf(model.entry(plan.action))), close)
        }
    }
}

@Composable
private fun ReserveEditor(
    position: Position, item: SetAsideItem?, preset: Preset?, busy: Boolean, dismiss: () -> Unit,
    buy: (QuickExpense) -> Unit, save: (ReservePlan) -> Unit,
) {
    var mode by rememberSaveable { mutableStateOf(Mode.TopUp) }
    var purpose by rememberSaveable { mutableStateOf(preset?.name.orEmpty()) }
    val held = item?.reserve?.cents ?: 0L
    val usual = preset?.cents?.decimal().orEmpty()
    val topUp = rememberSaveable { mutableStateOf(usual) }
    val releaseAmount = rememberSaveable { mutableStateOf(held.decimal()) }
    if (mode == Mode.Spend && item != null && held > 0) {
        QuickDetails(position, preset, item, dismiss, buy, busy = busy)
        return
    }
    val release = mode == Mode.ReleaseMoney
    var raw by if (release) releaseAmount else topUp
    val cents = raw.cents()
    val result = cents?.let {
        val action = when {
            item == null -> Hold(purpose.trim(), it, preset?.id)
            release -> Release(item.id, it.takeUnless { it == held })
            else -> Refill(item.id, it)
        }
        runCatching { position.planReserve(action) }
    }
    val plan = result?.getOrNull()
    Panel(if (item == null) "Set aside" else "Manage money", dismiss) {
        ProtectSheetChanges(purpose != preset?.name.orEmpty() ||
            topUp.value != usual || releaseAmount.value != held.decimal())
        if (preset != null) {
            Line(preset.name, money(preset.cents) + " each")
        } else if (item == null) Input("Purpose", purpose, { purpose = it })
        else Text(item.name, style = MaterialTheme.typography.titleMedium)
        if (item != null) {
            Line("Set aside now", money(held))
            val modes = if (held > 0) Mode.entries.toList() else listOf(Mode.TopUp, Mode.ReleaseMoney)
            val spend = guardedExit { mode = Mode.Spend }
            OptionStrip(modes.map { it.label }, mode.ordinal) {
                if (modes[it] == Mode.Spend) spend() else mode = modes[it]
            }
        }
        val problem = if (plan == null && raw.isNotBlank() && (purpose.isNotBlank() || item != null))
            result?.exceptionOrNull()?.message ?: "Enter a valid amount." else null
        GastaField(if (release) "Amount to release" else "Amount to set aside", raw, { raw = it },
            decimal = true, problem = problem)
        if (release) TextButton({ raw = held.decimal() }) { Text("Release all") }
        else if (preset != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                for (uses in 1L..3L) {
                    val amount = runCatching { Math.multiplyExact(uses, preset.cents) }.getOrNull()
                    TextButton({ raw = requireNotNull(amount).decimal() }, enabled = amount != null) {
                        Text(if (uses == 1L) "1 use" else "$uses uses")
                    }
                }
            }
        }
        Line("Available now", money(position.available))
        Line("Set aside after", plan?.remaining?.let(::money) ?: "—")
        if (preset != null) Hint(if (plan == null) "Enter an amount to see how many uses it covers."
            else usesLabel(plan.remaining / preset.cents, plan.remaining % preset.cents))
        MoneyTotal("Available after", plan?.availableAfter)
        Hint(if (release) "Released money becomes available again." else "You can release unused money at any time.")
        val label = when {
            item == null -> "Set aside"
            release -> "Release"
            else -> "Top up"
        }
        Primary(label + (if (plan != null) " " + money(requireNotNull(cents)) else ""), !busy && plan != null) {
            save(requireNotNull(plan))
        }
    }
}
