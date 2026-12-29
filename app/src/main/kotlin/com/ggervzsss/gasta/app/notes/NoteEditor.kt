package com.ggervzsss.gasta.app.notes

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

internal const val noteHint = "Planning a note leaves balances unchanged. Add a transaction when money moves."
private val categories = listOf("General", "Gifts", "Travel", "Home", "Shopping", "Repairs")

@Composable
internal fun NoteEditor(
    existing: OpenSheet?, busy: Boolean, close: () -> Unit, save: (OpenSheet) -> Unit,
) {
    var raw by rememberSaveable { mutableStateOf(existing?.cents?.decimal().orEmpty()) }
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(existing?.description.orEmpty()) }
    var date by rememberSaveable { mutableStateOf(existing?.date.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(existing?.category ?: "General") }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var custom by rememberSaveable { mutableStateOf(false) }
    var index by rememberSaveable { mutableStateOf<Int?>(null) }
    val portions = rememberSaveable(saver = draftItems<Portion>()) { existing?.portions.orEmpty().toMutableStateList() }
    val cents = raw.cents() ?: 0L
    val left = cents - portions.map { it.cents }.total()
    val current = index
    if (current != null) {
        val part = portions.getOrNull(current)
        Contribution(part, cents, left + (part?.cents ?: 0L), { index = null }) { changed ->
            if (changed == null) portions.removeAt(current)
            else if (part == null) portions.add(changed)
            else portions[current] = changed
            index = null
        }
        return
    }
    if (choosing) {
        var value by rememberSaveable { mutableStateOf(category.takeUnless { it in categories }.orEmpty()) }
        Panel("Note category", { choosing = false }) {
            ProtectSheetChanges(value != category.takeUnless { it in categories }.orEmpty())
            categories.forEach { option ->
                Choice(option, selected = category == option) { category = option; choosing = false; custom = false }
            }
            Choice("Custom category") { custom = true }
            if (custom) {
                Input("Category name", value, { value = it })
                Primary("Use category", value.isNotBlank()) { category = value.trim(); choosing = false; custom = false }
            }
        }
        return
    }
    Panel(if (existing == null) "New note" else "Edit note", close) {
        ProtectSheetChanges(raw != existing?.cents?.decimal().orEmpty() || title != existing?.title.orEmpty() ||
            description != existing?.description.orEmpty() || date != existing?.date.orEmpty() ||
            category != (existing?.category ?: "General") || portions.toList() != existing?.portions.orEmpty())
        GastaField("Amount (₱)", raw, { raw = it }, decimal = true,
            problem = if (raw.isNotEmpty() && cents == 0L) "Enter a positive amount." else null)
        Input("Title (optional)", title, { title = it })
        GastaField("Note (optional)", description, { description = it }, multiline = true)
        Choice("Category", category) { choosing = true }
        val validDate = date.isBlank() || date.calendarDay() != null
        CalendarField("Target date (optional) · YYYY-MM-DD", date, { date = it },
            problem = if (validDate) null else "Enter a valid date.")
        HorizontalDivider(color = LocalGastaColors.current.hairline)
        if (portions.isNotEmpty()) Text("Breakdown", style = MaterialTheme.typography.titleMedium)
        portions.forEachIndexed { i, part ->
            ContributionRow(part, money(part.cents)) { index = i }
        }
        TextButton({ index = portions.size }, enabled = left > 0) {
            Text(if (portions.isEmpty()) "+ Add breakdown" else "+ Add entry")
        }
        if (portions.isNotEmpty() && left != 0L) {
            Text(if (left > 0) "${money(left)} left to assign" else "${money(-left)} over the note amount",
                color = MaterialTheme.colorScheme.error)
        }
        Text(noteHint, style = MaterialTheme.typography.bodySmall)
        Primary("Save note", !busy && cents > 0 && validDate && (portions.isEmpty() || left == 0L)) {
            save(OpenSheet(title.trim(), portions.toList(), date.ifBlank { null }, category,
                existing?.archived ?: false, cents, description.trim(), existing?.pinned ?: false))
        }
    }
}

@Composable
private fun Contribution(
    part: Portion?, total: Long, available: Long, close: () -> Unit, update: (Portion?) -> Unit,
) {
    var mine by rememberSaveable { mutableStateOf(part?.mine ?: true) }
    var name by rememberSaveable { mutableStateOf(part?.person?.takeUnless { mine }.orEmpty()) }
    var source by rememberSaveable { mutableStateOf(part?.source.orEmpty()) }
    var raw by rememberSaveable { mutableStateOf(part?.cents?.decimal().orEmpty()) }
    val cents = raw.cents() ?: 0L
    Panel(if (part == null) "New contribution" else "Edit contribution", close) {
        ProtectSheetChanges(mine != (part?.mine ?: true) || name != part?.person?.takeUnless { mine }.orEmpty() ||
            source != part?.source.orEmpty() || raw != part?.cents?.decimal().orEmpty())
        Line("Note amount", money(total))
        OptionStrip(listOf("Me", "Someone else"), if (mine) 0 else 1) { mine = it == 0 }
        if (!mine) Input("Name", name, { name = it })
        Input("Contribution (₱)", raw, { raw = it }, true)
        Input("Source (optional)", source, { source = it })
        Text("This label won’t move money between accounts.", style = MaterialTheme.typography.bodySmall)
        Line("Left to assign", money(available - cents))
        Primary(if (part == null) "Add entry" else "Update entry",
            cents in 1..available && (mine || name.isNotBlank())) {
            update(Portion(if (mine) "You" else name.trim(), source.trim(), cents, mine))
        }
        if (part != null) TextButton({ update(null) }, Modifier.fillMaxWidth()) {
            Text("Remove entry", color = MaterialTheme.colorScheme.error)
        }
    }
}
