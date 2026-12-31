package com.ggervzsss.gasta.app.presets

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun PresetsScreen(
    position: Position, onSave: (Catalog, () -> Unit) -> Unit,
    onBack: () -> Unit, busy: Boolean,
    model: GastaModel, home: Dashboard, initialSlot: Int? = null, initialPreset: String? = null, categories: Boolean = false,
    history: (com.ggervzsss.gasta.app.history.HistoryFilter) -> Unit,
) {
    if (categories) return CategoryLibrary(home, model, busy, onBack, onSave, history)
    val catalog = position.catalog
    val startInGrid = initialSlot != null && catalog.presets.isNotEmpty()
    var tab by rememberSaveable { mutableStateOf(if (catalog.presets.isNotEmpty()) "Pinned" else "Library") }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(initialPreset ?: if (initialSlot != null && !startInGrid) "" else null) }
    var arranging by rememberSaveable { mutableStateOf(false) }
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
                    val review = { editing = null; chosen = null }
                    AlertDialog(
                        onDismissRequest = review,
                        title = { Text("Review changes") },
                        text = { Text("Presets changed while this editor was open. Reopen the item to review the latest values.") },
                        confirmButton = { TextButton(review) { Text("View presets") } },
                    )
                } else {
                    val done = { if (initialPreset != null || initialSlot != null) onBack() else editing = null }
                    PresetEditor(position, catalog.presets.find { it.id == editing }, done, busy, chosen) {
                        onSave(it, done)
                    }
                }
            }
            Top("Quick Add presets", back) {
                if (tab == "Library" && catalog.presets.size > 1) {
                    TextButton({ arranging = true }, enabled = !busy) { Text("Reorder") }
                }
                IconButton({ leave { editing = "" } }, Modifier.guide(Tour.Shortcuts)) {
                    Icon(painterResource(R.drawable.ic_plus), "Create preset")
                }
            }
            OptionStrip(listOf("Pinned", "Library"), if (tab == "Pinned") 0 else 1) { index ->
                leave { tab = if (index == 0) "Pinned" else "Library"; query = ""; chosen = null }
            }
            if (tab != "Pinned") {
                Spacer(Modifier.height(8.dp))
                SearchField(query, "Search presets") { query = it }
            }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
                when (tab) {
                    "Pinned" -> {
                        item { Line("Quick Add", "${pins.count { it != null }} of ${pins.size} pinned") }
                        item { Hint(if (chosen == null) "Choose any position to move or pin a preset." else "Tap a destination to move or swap. Tap again to cancel.") }
                        item {
                            PinGrid(catalog, pins, chosen) { slot, _ ->
                                val previous = chosen
                                if (previous == null) chosen = slot
                                else {
                                    if (pins[slot] != pins[previous]) {
                                        pins = pins.toMutableList().apply { this[slot] = pins[previous]; this[previous] = pins[slot] }
                                    }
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
                                    pins = pins.toMutableList().apply { this[slot] = null }
                                    chosen = null
                                }
                            }
                            items(catalog.presets.filterNot { it.id in pins || catalog.isArchived(it.category) }) { p ->
                                PresetRow(p, catalog, onClick = {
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
    if (arranging) {
        val index = remember(catalog) { catalog.presets.associateBy { it.id } }
        ReorderSheet("Reorder presets", catalog.presets.map { it.id }, { arranging = false },
            save = { ids ->
                if (ids == catalog.presets.map { it.id }) arranging = false
                else onSave(catalog.copy(presets = ids.map(index::getValue))) { arranging = false }
            }, name = { index.getValue(it).name }, busy = busy) { id ->
            val item = index.getValue(id)
            Illustration(catalogIcon(item.icon), size = 36.dp)
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Hint(money(item.cents))
            }
        }
    }
    catalog.presets.find { it.id == inspect }?.let { preset ->
        Panel("Preset details", { inspect = null }, details = true) {
            val finish = sheetFinish()
            MoneyHero(catalogIcon(preset.icon), preset.name, preset.cents)
            Line("Category", catalog.category(preset.category)?.name ?: "General")
            if (preset.note.isNotBlank()) Line("Expense note", preset.note)
            val pin = catalog.pins.indexOf(preset.id)
            Line("Quick Add position", if (pin < 0) "Unpinned" else "Position ${pin + 1}")
            if (catalog.isArchived(preset.category)) Hint("Paused while this category is archived.")
            Primary("Edit preset", !busy) { finish { inspect = null; editing = preset.id } }
        }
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
    var choosingIcon by rememberSaveable { mutableStateOf(false) }
    val cents = price.positiveCents()
    val others = catalog.presets.filterNot { it.id == id }
    val cleared = catalog.pins.map { it?.takeUnless { value -> value == id } }
    var choosingPin by rememberSaveable { mutableStateOf(false) }
    val dirty = name != original?.name.orEmpty() || price != original?.cents?.decimal().orEmpty() ||
        category != original?.category || note != original?.note.orEmpty() || icon != (original?.icon ?: "receipt") ||
        pin != (if (original == null && slot != null) slot else catalog.pins.indexOf(id))
    Panel(if (original == null) "New preset" else "Edit preset", back,
        action = if (original == null) null else ({
            IconButton({ deleting = true }, enabled = !busy) {
                Icon(painterResource(R.drawable.ic_delete), "Delete preset", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        })) {
        ProtectSheetChanges(dirty)
        Input("Preset name", name, { name = it })
        PriceField("Usual amount", price) { price = it }
        position.reserves.values.firstOrNull { it.preset == id && !it.released }?.let {
            if (cents != null) Text("${money(it.cents)} stays protected · ${it.cents / cents} uses and ${money(it.cents % cents)} remaining")
        }
        Choice("Category", catalog.category(category)?.name ?: "Optional") { select = true }
        if (catalog.isArchived(category)) Hint("Paused. Change or clear this category, or restore it in Settings.")
        Input("Expense note", note, { note = it })
        Choice("Icon", catalogSymbols.find { it.key == icon }?.label.orEmpty(),
            leading = { Illustration(catalogIcon(icon), size = 36.dp) }) { choosingIcon = true }
        Choice("Quick Add position", if (pin >= 0) "Position ${pin + 1}" else "Unpinned") { choosingPin = true }
        cleared.getOrNull(pin)?.let { other -> Text("This will unpin " + catalog.presets.first { it.id == other }.name) }
        Primary("Save preset", !busy && name.isNotBlank() && cents != null) {
            val p = Preset(id, name.trim(), cents!!, category, note.trim(), icon)
            val updated = if (original == null) catalog.presets + p else catalog.presets.map { if (it.id == id) p else it }
            save(catalog.copy(presets = updated,
                pins = cleared.mapIndexed { i, value -> if (i == pin) id else value }))
        }
    }
    if (choosingIcon) Panel("Preset icon", { choosingIcon = false }) {
        val finish = sheetFinish()
        SymbolPicker(icon, presetIconSuggestion(name, note, catalog.category(category))) {
            finish { icon = it; choosingIcon = false }
        }
    }
    if (choosingPin) Panel("Quick Add position", { choosingPin = false }) {
        val finish = sheetFinish()
        Choice("Unpinned", selected = pin < 0) { finish { pin = -1; choosingPin = false } }
        cleared.forEachIndexed { i, value ->
            val other = catalog.presets.find { it.id == value }
            Choice("Position ${i + 1}", other?.name ?: "Available", selected = i == pin) {
                finish { pin = i; choosingPin = false }
            }
        }
    }
    if (select) CategoryPicker(catalog, emptyList(), category, { category = it; select = false }, { select = false })
    if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Delete preset?") },
        text = { Text("Past expenses and money already set aside will stay intact.") },
        confirmButton = { TextButton({ save(catalog.copy(presets = others, pins = cleared)) }, enabled = !busy) { Text("Delete") } },
        dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } })
}
