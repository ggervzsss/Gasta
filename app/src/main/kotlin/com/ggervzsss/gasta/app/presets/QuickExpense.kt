package com.ggervzsss.gasta.app.presets

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.Instant

data class QuickExpense(
    val name: String,
    val preset: Preset?,
    val quote: PresetQuote,
    val at: Long?,
    val confirmed: Boolean = false,
)

internal fun GastaModel.recordQuickExpense(
    home: Dashboard, expense: QuickExpense, operation: String, details: (String) -> Unit, saved: () -> Unit,
) {
    val p = home.position
    val preset = expense.preset
    val quote = expense.quote
    val purchase = quote.purchase
    val now = clock.millis()
    val time = expense.at ?: now
    launchChecked {
        require(home.active && time <= now && budgetDay(Instant.ofEpochMilli(time)).toString() == home.today) {
            "Choose a time within the active budget day. Use History for an earlier day."
        }
        require(preset == null || preset in p.catalog.presets) { "This preset changed. Check the latest price." }
        require(purchase.reserve != null || !p.catalog.isArchived(preset?.category)) {
            "This preset is paused. Change or restore its category."
        }
        val current = purchase.reserve?.let { p.reserveQuote(it, purchase.cents) }
            ?: p.quote(requireNotNull(preset).id, purchase.cents, preset.category)
        require(quote == current && current.after >= 0 && (!current.confirm || expense.confirmed)) {
            "Available money changed. Review this expense."
        }
        val item = entry(purchase.copy(supplementConfirmed = expense.confirmed),
            preset?.note?.takeIf { it.isNotBlank() } ?: expense.name, time)
        submitWithNotice(home.command(add = listOf(item), id = operation), SaveNotice("Expense saved") { undoQuickExpense(home, item, details) }, saved)
    }
}

private fun GastaModel.undoQuickExpense(home: Dashboard, item: Entry, details: (String) -> Unit) {
    launchChecked {
        val current = store.home()
        val receipt = requireNotNull(store.detail(item.id)) { "This expense is no longer in History." }
        if (current.today == home.today && current.cursor.generation == home.cursor.generation &&
            receipt.entry == item && store.dependents(item.id).isEmpty()) {
            submit(current.command(remove = listOf(item.id), reason = "Undo Quick Add")) {}
        } else details(item.id)
    }
}

internal fun usesLabel(uses: Long, extra: Long): String {
    val count = if (uses == 1L) "1 full use" else "$uses full uses"
    return if (extra == 0L) count else "$count · ${money(extra)} extra"
}

@Composable
internal fun QuickDetails(
    position: Position, preset: Preset?, reserve: SetAsideItem?, dismiss: () -> Unit,
    onBuy: (QuickExpense) -> Unit, initialTime: Long? = null, busy: Boolean = false,
    manage: (() -> Unit)? = null, start: (() -> Unit)? = null, hideRequested: Boolean = false,
) {
    val name = preset?.name ?: requireNotNull(reserve).name
    var raw by rememberSaveable { mutableStateOf(preset?.cents?.decimal().orEmpty()) }
    var at by rememberSaveable { mutableStateOf(initialTime) }
    var choosingTime by rememberSaveable { mutableStateOf(false) }
    val cents = raw.positiveCents()
    val quote = cents?.let {
        if (reserve != null) position.reserveQuote(reserve.id, it)
        else position.quote(requireNotNull(preset).id, it, preset.category)
    }
    val validTime = at?.let { budgetDay(Instant.ofEpochMilli(it)).toString() == position.cashDay } ?: true
    val originalPrice = rememberSaveable { preset?.cents ?: 0L }
    val title = when {
        preset == null -> "Spend from set aside"
        manage == null -> "Review expense"
        else -> "Preset details"
    }
    Panel(title, dismiss, details = preset != null, hideRequested = hideRequested) {
        ProtectSheetChanges(raw != preset?.cents?.decimal().orEmpty() || at != initialTime)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Illustration(preset?.let { catalogIcon(it.icon) } ?: R.drawable.art_wallet)
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                if (preset != null) {
                    val slot = position.catalog.pins.indexOf(preset.id)
                    Hint(if (slot >= 0) "Pinned · Position ${slot + 1}" else "Preset library")
                }
            }
            if (manage != null) TextButton(guardedExit(manage), enabled = !busy) { Text(if (preset != null) "Edit preset" else "Manage") }
        }
        HorizontalDivider(color = LocalGastaColors.current.hairline)
        if (preset != null) {
            Line("Category", position.catalog.category(preset.category)?.name ?: "General")
            if (preset.note.isNotBlank()) Line("Note", preset.note)
            Line("Usual price", money(preset.cents))
            if (originalPrice != preset.cents) Hint("The usual price changed. Check the amount for this purchase.")
        } else if (reserve?.reserve?.preset != null) {
            Hint("This preset was removed. The money is still yours to spend or release.")
        }
        if (reserve != null) {
            Line("Set aside", money(reserve.reserve.cents) + " held")
            if (preset != null) Hint(usesLabel(requireNotNull(reserve.uses), requireNotNull(reserve.extra)))
        }
        if (reserve == null && position.catalog.isArchived(preset?.category)) {
            Hint("This preset is paused. Edit the preset to change its category or restore the category in Settings.")
            return@Panel
        }
        PriceField("Amount this time", raw) { raw = it }
        if (reserve != null && preset == null) {
            TextButton({ raw = reserve.reserve.cents.decimal() }) { Text("Use all") }
        }
        TextButton({ choosingTime = true }, Modifier.fillMaxWidth()) { Text("Set time · " + timeLabel(at)) }
        when {
            position.cashDay == null -> {
                Text("Start a daily budget before using Quick Add.")
                if (start != null) Primary("Start budget", !busy, click = guardedExit(start))
            }
            !validTime -> Text("Choose a time in this budget day. For earlier days use History.",
                color = MaterialTheme.colorScheme.error)
            quote == null -> {
                if (reserve != null) {
                    Line("Covered by set aside", "—")
                    Line("Left set aside", "—")
                }
                Line("From available cash", "—")
                MoneyTotal("Available after", null)
                Primary("Record expense", false) {}
            }
            else -> {
                val covered = quote.purchase.reservedCents
                if (reserve != null) {
                    Line("Covered by set aside", money(covered))
                    Line("Left set aside", money(reserve.reserve.cents - covered))
                }
                Line("From available cash", money(cents - covered))
                if (quote.after < 0) Text("Short by " + money(-quote.after), color = MaterialTheme.colorScheme.error)
                else {
                    MoneyTotal("Available after", quote.after)
                    if (quote.confirm) Hint("Use ${money(cents - covered)} of available money to cover the difference?")
                    Primary(if (quote.confirm) "Confirm and use free cash" else "Record " + money(cents), !busy) {
                        onBuy(QuickExpense(name, preset, quote, at, confirmed = quote.confirm))
                    }
                }
            }
        }
    }
    if (choosingTime) {
        val now = System.currentTimeMillis()
        TimePanel(at ?: now, now, { choosingTime = false }, requiredDay = position.cashDay) { at = it; choosingTime = false }
    }
}
