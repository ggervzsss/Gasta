package com.ggervzsss.gasta.app.presets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

private data class QuickItem(val preset: Preset?, val held: SetAsideItem?, val slot: Int?) {
    val name get() = held?.name ?: requireNotNull(preset).name
    val key get() = held?.let { "reserve-${it.id}" } ?: "preset-${requireNotNull(preset).id}"
}

@Composable
fun QuickPanel(
    position: Position,
    onBuy: (QuickExpense) -> Unit,
    onPin: (Int) -> Unit,
    onSetup: () -> Unit,
    onReserves: () -> Unit,
    busy: Boolean,
    modifier: Modifier = Modifier,
    at: Long? = null,
    review: Boolean = false,
) {
    val catalog = position.catalog
    val scale = LocalDensity.current.fontScale
    val columns = if (scale >= 1.3f) 2 else 3
    var query by rememberSaveable { mutableStateOf("") }
    var browsing by rememberSaveable { mutableStateOf(false) }
    var inspecting by rememberSaveable { mutableStateOf<String?>(null) }
    val saved = remember(position) {
        position.setAsideItems().filter { it.reserve.cents > 0 }.map {
            QuickItem(it.preset, it, null)
        }
    }
    val hiddenPins = remember(saved) { saved.mapNotNull { it.preset?.id }.toSet() }
    val shown = remember(catalog, saved, query) {
        val search = catalog.search(query).map { it.id }.toSet()
        val reserves = saved.filter { it.name.contains(query.trim(), true) || it.preset?.id in search }
        val rest = if (query.isBlank()) catalog.pins.mapNotNull { id -> catalog.presets.find { it.id == id } }
            else catalog.presets.filter { it.id in search }
        val items = rest.filter { it.id !in hiddenPins && !catalog.isArchived(it.category) }.map {
            QuickItem(it, null, catalog.pins.indexOf(it.id).takeIf { slot -> slot >= 0 })
        }
        reserves to items
    }
    val validTime = at?.let { budgetDay(java.time.Instant.ofEpochMilli(it)).toString() == position.cashDay } ?: true
    fun inspect(item: QuickItem) { if (!busy) inspecting = item.key }
    // A fast commit can finish between the two taps of a single double tap.
    val doubleTap = androidx.compose.ui.platform.LocalViewConfiguration.current.doubleTapTimeoutMillis
    var lastPurchase by remember { mutableStateOf<Pair<String, Long>?>(null) }
    fun choose(item: QuickItem) {
        if (busy) return
        val p = item.preset
        if (review || p == null || position.cashDay == null || !validTime) return inspect(item)
        val quote = position.quote(p.id, p.cents, p.category)
        if (quote.confirm || quote.after < 0) inspect(item)
        else {
            val now = android.os.SystemClock.uptimeMillis()
            val last = lastPurchase
            if (last != null && last.first == p.id && now - last.second < doubleTap) return
            lastPurchase = p.id to now
            onBuy(QuickExpense(item.name, p, quote, at))
        }
    }
    val state = rememberLazyListState()
    LaunchedEffect(query) { state.scrollToItem(0) }
    LazyColumn(
        modifier.imePadding().padding(horizontal = GastaSize.gutter), state = state,
        contentPadding = PaddingValues(bottom = 20.dp),
    ) {
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (position.cashDay == null) TextButton(onSetup) { Text("Start budget") }
                else {
                    Hint("Available today")
                    Text(money(position.available), style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center, color = LocalGastaColors.current.amount)
                }
            }
            SearchField(query, "Search presets and purposes") { query = it }
        }
        if (shown.first.isNotEmpty()) {
            item {
                SectionLink("Set aside", money(position.reserved) + "  ›", onReserves)
            }
            val visible = if (query.isBlank()) shown.first.take(3) else shown.first
            items(visible.chunked(columns), key = { it.first().key }) { row ->
                QuickRow(row, columns, ::choose, if (review) null else ::inspect)
            }
            if (visible.size < shown.first.size) item {
                TextButton(onReserves, Modifier.fillMaxWidth()) { Text("See all ${shown.first.size} purposes") }
            }
        } else if (query.isBlank() && position.cashDay != null) item {
            SectionLink("Set aside", "Add money  ›", onReserves)
        }
        item {
            SectionLink(if (query.isBlank()) "Pinned presets" else "Results", "Browse  ›") { browsing = true }
        }
        items(shown.second.chunked(columns), key = { it.first().key }) { row ->
            QuickRow(row, columns, ::choose, if (review) null else ::inspect)
        }
        if (query.isBlank() && null in catalog.pins) {
            item {
                val gap = catalog.pins.indexOf(null)
                TextButton({ onPin(gap) }, Modifier.semantics { contentDescription = "Position ${gap + 1}" }) {
                    Text("+ Pin preset")
                }
            }
        }
        if (query.isNotBlank() && shown.first.isEmpty() && shown.second.isEmpty()) item {
            Hint("No matches. Try another name, category or note.")
        }
    }
    if (browsing) {
        BrowsePresets(catalog, hiddenPins, query, { browsing = false }) { preset ->
            val linked = saved.find { it.preset?.id == preset.id }
            inspect(linked ?: QuickItem(preset, null, null))
        }
    }
    // A library pick can be outside both the pinned grid and the current search.
    val selected = inspecting?.let { key ->
        saved.find { it.key == key } ?: catalog.presets.find {
            "preset-${it.id}" == key && it.id !in hiddenPins && !catalog.isArchived(it.category)
        }?.let { QuickItem(it, null, null) }
    }
    if (selected != null) key(selected.key) {
        val preset = selected.preset
        QuickDetails(position, preset, selected.held, { inspecting = null }, {
            inspecting = null
            browsing = false
            onBuy(it)
        }, at, busy,
            manage = if (preset == null) ({ inspecting = null; onReserves() }) else null,
            start = { inspecting = null; onSetup() })
    } else if (inspecting != null) {
        Panel("Preset changed", { inspecting = null }) {
            Text("This item is no longer available. Review the current list.")
            Primary("Done") { inspecting = null }
        }
    }
}

@Composable
private fun BrowsePresets(
    catalog: Catalog, reserved: Set<String>, initialQuery: String, close: () -> Unit, choose: (Preset) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val matches = remember(catalog, reserved, query) {
        catalog.search(query).filter { !catalog.isArchived(it.category) || it.id in reserved }
    }
    GastaSheet("Review a preset", close) {
        SearchField(query, "Search presets") { query = it }
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
            if (matches.isEmpty()) item { Hint("No matching presets.") }
            items(matches, key = { it.id }) { preset ->
                PresetRow(preset, catalog, onClick = { choose(preset) })
            }
        }
    }
}

@Composable
private fun SectionLink(title: String, action: String, click: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton(click) { Text(action) }
    }
}

@Composable
private fun QuickRow(row: List<QuickItem>, columns: Int, buy: (QuickItem) -> Unit, inspect: ((QuickItem) -> Unit)?) {
    // Measure at the actual column width. An intrinsic estimate can clip a wrapped price.
    Row(Modifier.fillMaxWidth()) {
        row.forEach { item ->
            Column(Modifier.weight(1f).clip(MaterialTheme.shapes.small)
                .presetClicks({ buy(item) }, inspect?.let { action -> { action(item) } })
                .semantics { item.slot?.let { contentDescription = "Position ${it + 1}" } }
                .padding(horizontal = 3.dp, vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Illustration(catalogIcon(item.preset?.icon), size = 39.dp)
                Text(item.name, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(item.preset?.let { money(it.cents) + if (item.held != null) " each" else "" } ?: "Enter amount",
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                item.held?.let {
                    Text(money(it.reserve.cents) + " left", color = LocalGastaColors.current.amount,
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
    }
    HorizontalDivider(color = LocalGastaColors.current.hairline)
}
