package com.ggervzsss.gasta.app.presets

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

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items

@Composable
internal fun DiscardDialog(discard: () -> Unit, dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text("Discard changes?") },
        confirmButton = { TextButton(discard) { Text("Discard") } }, dismissButton = { TextButton(dismiss) { Text("Keep editing") } })
}

@Composable
internal fun PresetDetails(
    position: Position, preset: Preset, dismiss: () -> Unit,
    onBuy: (Preset, Long, Boolean) -> Unit, manage: () -> Unit,
) {
    var raw by rememberSaveable { mutableStateOf(preset.cents.decimal()) }
    CatalogSheet(preset.name, dismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Hint(listOfNotNull(position.catalog.category(preset.category)?.name, preset.note.ifBlank { null }).joinToString(" · "))
            Line("Usual price", money(preset.cents))
            PriceField("Amount this time", raw) { raw = it }
            val cents = raw.positiveCents()
            val quote = cents?.let { position.quote(preset.id, it, preset.category) }
            if (position.cashDay == null) Text("Start a daily budget before using Quick Add.")
            else if (quote != null) {
                val reserved = quote.purchase.reservedCents
                if (reserved > 0) Line("Set aside", money(reserved))
                Line("From available cash", money(cents - reserved))
                if (quote.after < 0) Text("Short by " + money(-quote.after), color = MaterialTheme.colorScheme.error)
                else Line("Available after", money(quote.after))
                MainButton(if (quote.confirm) "Confirm and use free cash" else "Record " + money(cents), quote.after >= 0) {
                    onBuy(preset, cents, quote.confirm)
                }
            }
            TextButton(manage) { Text("Manage preset") }
        }
    }
}

@Composable
fun PresetsScreen(
    position: Position, onSave: (Catalog, () -> Unit) -> Unit,
    onBuy: (Preset, Long, Boolean) -> Unit, onBack: () -> Unit, busy: Boolean,
    model: GastaModel, home: Dashboard, initialSlot: Int? = null, initialPreset: String? = null,
) {
    val catalog = position.catalog
    val startInGrid = initialSlot != null && catalog.presets.isNotEmpty()
    var tab by rememberSaveable { mutableStateOf(if (startInGrid) "Pinned" else "Library") }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(initialPreset ?: if (initialSlot != null && !startInGrid) "" else null) }
    var inspect by rememberSaveable { mutableStateOf<String?>(null) }
    var chosen by rememberSaveable { mutableStateOf(initialSlot) }
    var pins by rememberSaveable(catalog.pins) { mutableStateOf(catalog.pins) }
    var leaving by remember { mutableStateOf<(() -> Unit)?>(null) }
    val dirty = pins != catalog.pins
    fun leave(action: () -> Unit) { if (dirty) leaving = action else action() }
    val back = { leave(onBack) }
    BackHandler(onBack = back)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().imePadding().padding(horizontal = 12.dp)) {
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
                    CategoryEditor(catalog, catalog.category(editing), { editing = null }, busy, model, home, save)
                else PresetEditor(position, catalog.presets.find { it.id == editing }, {
                    if (initialPreset != null || initialSlot != null) onBack() else editing = null
                }, busy, chosen, save)
                return@Column
            }
            Top("Manage presets", back) {
                if (tab != "Pinned") TextButton({ editing = "" }) { Text("New") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf("Library", "Pinned", "Categories").forEach { item ->
                    FilterChip(tab == item, { leave { tab = item; query = ""; chosen = null } }, { Text(item) })
                }
            }
            if (tab != "Pinned") SearchField(query, "Search " + tab.lowercase()) { query = it }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
                when (tab) {
                    "Categories" -> items(catalog.categories.filter { it.name.contains(query, true) }.sortedBy { it.name }, key = { it.id }) { c ->
                        CategoryRow(c) { editing = c.id }
                    }
                    "Pinned" -> {
                        item { Hint(if (chosen == null) "Choose any position to move or pin a preset." else "Tap a destination to move or swap. Tap again to cancel.") }
                        item {
                            PinGrid(catalog, pins, chosen) { slot, _ ->
                                val previous = chosen
                                if (previous == null) chosen = slot
                                else {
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
                                    pins = pins.toMutableList().apply { this[slot] = null }
                                    chosen = null
                                }
                            }
                            items(catalog.presets.filterNot { it.id in pins }) { p ->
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
            if (tab == "Pinned") MainButton("Save pins", dirty && !busy) { onSave(catalog.copy(pins = pins)) { chosen = null; if (initialSlot != null) onBack() } }
        }
    }
    leaving?.let { go ->
        AlertDialog(onDismissRequest = { leaving = null }, title = { Text("Save pin changes?") }, confirmButton = {
            TextButton({ onSave(catalog.copy(pins = pins)) { leaving = null; go() } }) { Text("Save pins") }
        }, dismissButton = { TextButton({ pins = catalog.pins; leaving = null; go() }) { Text("Discard") } })
    }
    catalog.presets.find { it.id == inspect }?.let { preset ->
        PresetDetails(position, preset, { inspect = null }, onBuy) { editing = preset.id; inspect = null }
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
    BackHandler(onBack = back)
    Top(if (original == null) "New preset" else "Edit preset", back)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Input("Preset name", name, { name = it })
        PriceField("Usual amount", price) { price = it }
        position.reserves.values.firstOrNull { it.preset == id && !it.released }?.let {
            if (cents != null) Text("${money(it.cents)} stays protected · ${it.cents / cents} uses and ${money(it.cents % cents)} remaining")
        }
        Choice("Category", catalog.category(category)?.name ?: "Optional") { select = true }
        Input("Expense note", note, { note = it })
        SymbolPicker(icon) { icon = it }
        Text("Pin position · " + if (pin >= 0) (pin + 1).toString() else "Unpinned")
        repeat(2) { row ->
            Row(Modifier.fillMaxWidth()) {
                repeat(6) { col ->
                    val index = row * 6 + col
                    FilterChip(pin == index, { pin = if (pin == index) -1 else index }, { Text((index+1).toString()) }, Modifier.weight(1f))
                }
            }
        }
        cleared.getOrNull(pin)?.let { other -> Text("This will unpin " + catalog.presets.first { it.id == other }.name) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Library position ${order + 1}", Modifier.weight(1f))
            TextButton({ order-- }, enabled = order > 0) { Text("Up") }
            TextButton({ order++ }, enabled = order < others.size) { Text("Down") }
        }
        MainButton("Save preset", !busy && name.isNotBlank() && cents != null) {
            val p = Preset(id, name.trim(), cents!!, category, note.trim(), icon)
            save(catalog.copy(presets = others.toMutableList().apply { add(order.coerceIn(0, size), p) },
                pins = cleared.mapIndexed { i, value -> if (i == pin) id else value }))
        }
        if (original != null) TextButton({ deleting = true }) { Text("Delete preset", color = MaterialTheme.colorScheme.error) }
    }
    if (select) CategoryPicker(catalog, emptyList(), category, { category = it; select = false }, { select = false })
    if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Delete preset?") },
        text = { Text("Past expenses and money already set aside will stay intact.") },
        confirmButton = { TextButton({ save(catalog.copy(presets = others, pins = cleared)) }) { Text("Delete") } },
        dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } })
}
