package com.ggervzsss.gasta.app.presets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.settings.DividerLine
import com.ggervzsss.gasta.app.settings.Feedback
import com.ggervzsss.gasta.app.settings.interactionFeedback
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun DiscardDialog(discard: () -> Unit, dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text("Discard changes?") },
        confirmButton = { TextButton(discard) { Text("Discard") } }, dismissButton = { TextButton(dismiss) { Text("Keep editing") } })
}

@Composable
internal fun PresetsScreen(
    position: Position, onSave: (Catalog, () -> Unit) -> Unit,
    onBuy: (QuickExpense) -> Unit, onBack: () -> Unit, busy: Boolean,
    model: GastaModel, home: Dashboard, initialSlot: Int? = null, initialPreset: String? = null, categories: Boolean = false,
    history: (com.ggervzsss.gasta.app.history.HistoryFilter) -> Unit, start: () -> Unit,
) {
    val catalog = position.catalog
    val startInGrid = initialSlot != null && catalog.presets.isNotEmpty()
    val pulse = interactionFeedback(Feedback.Reorder)
    var tab by rememberSaveable { mutableStateOf(if (categories) "Categories" else if (catalog.presets.isNotEmpty()) "Pinned" else "Library") }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(initialPreset ?: if (initialSlot != null && !startInGrid) "" else null) }
    var inspect by rememberSaveable { mutableStateOf<String?>(null) }
    var chosen by rememberSaveable { mutableStateOf(initialSlot) }
    var pins by rememberSaveable(catalog.pins) { mutableStateOf(catalog.pins) }
    var leaving by remember { mutableStateOf<(() -> Unit)?>(null) }
    val dirty = pins != catalog.pins
    fun leave(action: () -> Unit) { if (dirty) leaving = action else action() }
    val back = { leave(onBack) }
    // Modal editors handle their own dismissal. Let NavDisplay preview clean page pops.
    BackHandler(enabled = dirty, onBack = back)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().imePadding().padding(horizontal = GastaSize.gutter)) {
            if (editing != null) {
                val original = remember(editing) { catalog }
                if (original != catalog) {
                    Top("Review changes", { editing = null })
                    Text("Presets changed while this editor was open. Reopen the item to review the latest values.")
                    return@Column
                }
                val save: (Catalog) -> Unit = { next ->
                    onSave(next) {
                        if (initialPreset != null || initialSlot != null) onBack() else editing = null
                    }
                }
                if (tab == "Categories")
                    CategoryEditor(catalog, catalog.category(editing), { editing = null }, busy, model, home, save, history)
                else PresetEditor(position, catalog.presets.find { it.id == editing }, {
                    if (initialPreset != null || initialSlot != null) onBack() else editing = null
                }, busy, chosen, save)
            }
            Top(if (categories) "Categories" else "Quick Add presets", back) {
                IconButton({ leave { editing = "" } }) {
                    Icon(painterResource(R.drawable.ic_plus), if (categories) "New category" else "Create preset")
                }
            }
            if (!categories) {
                OptionStrip(listOf("Pinned", "Library"), if (tab == "Pinned") 0 else 1) { index ->
                    leave { tab = if (index == 0) "Pinned" else "Library"; query = ""; chosen = null }
                }
            }
            if (tab != "Pinned") SearchField(query, if (categories) "Search categories" else "Search presets") { query = it }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
                when (tab) {
                    "Categories" -> items(catalog.categories.filter { it.name.contains(query, true) }, key = { it.id }) { c ->
                        val count = catalog.presets.count { it.category == c.id }
                        ActionRow(catalogIcon(c.icon), c.name, value = when (count) {
                            0 -> null
                            1 -> "1 preset"
                            else -> "$count presets"
                        }) { editing = c.id }
                        DividerLine()
                    }
                    "Pinned" -> {
                        item { Line("Quick Add", "${pins.count { it != null }} of ${pins.size} pinned") }
                        item { Hint(if (chosen == null) "Choose any position to move or pin a preset." else "Tap a destination to move or swap. Tap again to cancel.") }
                        item {
                            PinGrid(catalog, pins, chosen) { slot, _ ->
                                val previous = chosen
                                if (previous == null) chosen = slot
                                else {
                                    pulse()
                                    pins = pins.toMutableList().apply { this[slot] = pins[previous]; this[previous] = pins[slot] }
                                    chosen = null
                                }
                            }
                        }
                        chosen?.let { slot ->
                            if (pins[slot] == null) item {
                                Choice("Create preset at position ${slot + 1}") { leave { editing = "" } }
                            }
                            if (pins[slot] != null) item {
                                Choice("Unpin from position " + (slot + 1)) {
                                    pulse()
                                    pins = pins.toMutableList().apply { this[slot] = null }
                                    chosen = null
                                }
                            }
                            items(catalog.presets.filterNot { it.id in pins }) { p ->
                                PresetRow(p, catalog, onClick = {
                                    pulse()
                                    pins = pins.toMutableList().apply { this[slot] = p.id }
                                    chosen = null
                                })
                            }
                        }
                    }
                    else -> {
                        if (catalog.presets.isEmpty()) item { Choice("New preset", "Set up a regular expense") { editing = "" } }
                        items(catalog.search(query), key = { it.id }) { p -> PresetRow(p, catalog, onClick = { inspect = p.id }) }
                    }
                }
            }
            if (tab == "Pinned") Primary("Save pins", dirty && !busy) { onSave(catalog.copy(pins = pins)) { chosen = null; if (initialSlot != null) onBack() } }
        }
    }
    leaving?.let { go ->
        AlertDialog(onDismissRequest = { leaving = null }, title = { Text("Save pin changes?") }, confirmButton = {
            TextButton({ onSave(catalog.copy(pins = pins)) { leaving = null; go() } }) { Text("Save pins") }
        }, dismissButton = { TextButton({ pins = catalog.pins; leaving = null; go() }) { Text("Discard") } })
    }
    catalog.presets.find { it.id == inspect }?.let { preset ->
        val linked = position.setAsideItems().find { it.preset?.id == preset.id && it.reserve.cents > 0 }
        QuickDetails(position, preset, linked, { inspect = null }, onBuy, busy = busy,
            manage = { editing = preset.id; inspect = null }, start = { inspect = null; start() })
    }
}

@Composable
private fun PresetEditor(position: Position, original: Preset?, back: () -> Unit, busy: Boolean, slot: Int?, save: (Catalog) -> Unit) {
    val catalog = position.catalog
    val id = rememberSaveable { original?.id ?: newId() }
    var name by rememberSaveable { mutableStateOf(original?.name.orEmpty()) }
    var price by rememberSaveable { mutableStateOf(original?.cents?.decimal().orEmpty()) }
    var category by rememberSaveable { mutableStateOf(original?.category) }
    var note by rememberSaveable { mutableStateOf(original?.note.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(original?.icon ?: "receipt") }
    var select by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var pin by rememberSaveable { mutableIntStateOf(if (original == null && slot != null) slot else catalog.pins.indexOf(id)) }
    var order by rememberSaveable { mutableIntStateOf(original?.let { catalog.presets.indexOf(it) } ?: catalog.presets.size) }
    val cents = price.positiveCents()
    val others = catalog.presets.filterNot { it.id == id }
    val cleared = catalog.pins.map { it?.takeUnless { value -> value == id } }
    var confirmClose by rememberSaveable { mutableStateOf(false) }
    var choosingPin by rememberSaveable { mutableStateOf(false) }
    val dirty = name != original?.name.orEmpty() || price != original?.cents?.decimal().orEmpty() ||
        category != original?.category || note != original?.note.orEmpty() || icon != (original?.icon ?: "receipt") ||
        pin != (if (original == null && slot != null) slot else catalog.pins.indexOf(id)) ||
        order != (original?.let { catalog.presets.indexOf(it) } ?: catalog.presets.size)
    val leave = { if (dirty) confirmClose = true else back() }
    Panel(if (original == null) "New preset" else "Edit preset", leave) {
        Input("Preset name", name, { name = it })
        PriceField("Usual amount", price) { price = it }
        position.reserves.values.firstOrNull { it.preset == id && !it.released }?.let {
            if (cents != null) Text("${money(it.cents)} stays protected · ${it.cents / cents} uses and ${money(it.cents % cents)} remaining")
        }
        Choice("Category", catalog.category(category)?.name ?: "Optional") { select = true }
        Input("Expense note", note, { note = it })
        SymbolPicker(icon) { icon = it }
        Choice("Quick Add position", if (pin >= 0) "Position ${pin + 1}" else "Unpinned") { choosingPin = true }
        cleared.getOrNull(pin)?.let { other -> Text("This will unpin " + catalog.presets.first { it.id == other }.name) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Library position ${order + 1}", Modifier.weight(1f))
            TextButton({ order-- }, enabled = order > 0) { Text("Up") }
            TextButton({ order++ }, enabled = order < others.size) { Text("Down") }
        }
        Primary("Save preset", !busy && name.isNotBlank() && cents != null) {
            val p = Preset(id, name.trim(), cents!!, category, note.trim(), icon)
            save(catalog.copy(presets = others.toMutableList().apply { add(order.coerceIn(0, size), p) },
                pins = cleared.mapIndexed { i, value -> if (i == pin) id else value }))
        }
        if (original != null) TextButton({ deleting = true }) { Text("Delete preset", color = MaterialTheme.colorScheme.error) }
    }
    if (confirmClose) DiscardDialog(back) { confirmClose = false }
    if (choosingPin) Panel("Quick Add position", { choosingPin = false }) {
        Choice("Unpinned", selected = pin < 0) { pin = -1; choosingPin = false }
        cleared.forEachIndexed { i, value ->
            val other = catalog.presets.find { it.id == value }
            Choice("Position ${i + 1}", other?.name ?: "Available", selected = i == pin) {
                pin = i
                choosingPin = false
            }
        }
    }
    if (select) CategoryPicker(catalog, emptyList(), category, { category = it; select = false }, { select = false })
    if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Delete preset?") },
        text = { Text("Past expenses and money already set aside will stay intact.") },
        confirmButton = { TextButton({ save(catalog.copy(presets = others, pins = cleared)) }) { Text("Delete") } },
        dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } })
}
