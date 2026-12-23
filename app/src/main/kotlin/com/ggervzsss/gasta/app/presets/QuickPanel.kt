package com.ggervzsss.gasta.app.presets

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.selection.toggleable
import com.ggervzsss.gasta.app.design.GastaSize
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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.Illustration
import com.ggervzsss.gasta.app.design.LocalGastaColors
import com.ggervzsss.gasta.app.Panel
import com.ggervzsss.gasta.app.Primary
import com.ggervzsss.gasta.ledger.*

private data class QuickItem(val preset: Preset?, val held: SetAsideItem?, val slot: Int?) {
    val name get() = held?.name ?: requireNotNull(preset).name
    val key get() = held?.let { "reserve-${it.id}" } ?: "preset-${requireNotNull(preset).id}"
}

@Composable
fun QuickPanel(
    position: Position,
    onBuy: (QuickExpense) -> Unit,
    onManage: (Int?, String?) -> Unit,
    onSetup: () -> Unit,
    onReserves: () -> Unit,
    busy: Boolean,
    modifier: Modifier = Modifier,
    at: Long? = null,
) {
    val catalog = position.catalog
    var query by rememberSaveable { mutableStateOf("") }
    var editFirst by rememberSaveable { mutableStateOf(false) }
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
        val items = rest.filter { it.id !in hiddenPins }.map {
            QuickItem(it, null, catalog.pins.indexOf(it.id).takeIf { slot -> slot >= 0 })
        }
        reserves to items
    }
    val validTime = at?.let { budgetDay(java.time.Instant.ofEpochMilli(it)).toString() == position.cashDay } ?: true
    fun inspect(item: QuickItem) { inspecting = item.key }
    fun choose(item: QuickItem) {
        if (busy) return
        val p = item.preset
        if (editFirst || p == null || position.cashDay == null || !validTime) return inspect(item)
        val quote = position.quote(p.id, p.cents, p.category)
        if (quote.confirm || quote.after < 0) inspect(item)
        else onBuy(QuickExpense(item.name, p, quote, at))
    }
    val state = rememberLazyListState()
    LaunchedEffect(query) { state.scrollToItem(0) }
    LazyColumn(
        modifier.imePadding().padding(horizontal = GastaSize.gutter), state = state,
        contentPadding = PaddingValues(bottom = 20.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                if (position.cashDay == null) TextButton(onSetup, Modifier.weight(1f)) { Text("Start budget") }
                else Column(Modifier.weight(1f)) {
                    Hint("Available today")
                    Text(money(position.available), style = MaterialTheme.typography.titleLarge,
                        color = LocalGastaColors.current.amount)
                }
                Row(Modifier.heightIn(min = GastaSize.touch).toggleable(editFirst, role = Role.Switch,
                    onValueChange = { editFirst = it }), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Edit first", style = MaterialTheme.typography.labelMedium)
                    Switch(editFirst, onCheckedChange = null)
                }
            }
            Spacer(Modifier.height(8.dp))
            SearchField(query, "Search presets and purposes") { query = it }
        }
        if (shown.first.isNotEmpty()) {
            item {
                SectionLink("Set aside", money(position.reserved) + "  ›", onReserves)
            }
            val visible = if (query.isBlank()) shown.first.take(3) else shown.first
            items(visible.chunked(3), key = { it.first().key }) { row ->
                QuickRow(row, ::choose, ::inspect)
            }
            if (visible.size < shown.first.size) item {
                TextButton(onReserves, Modifier.fillMaxWidth()) { Text("See all ${shown.first.size} purposes") }
            }
        } else if (query.isBlank() && position.cashDay != null) item {
            SectionLink("Set aside", "Add money  ›", onReserves)
        }
        item {
            SectionLink(if (query.isBlank()) "Pinned presets" else "Results", "Browse  ›") { onManage(null, null) }
        }
        items(shown.second.chunked(3), key = { it.first().key }) { row ->
            QuickRow(row, ::choose, ::inspect)
        }
        if (query.isBlank() && null in catalog.pins) {
            item {
                val gap = catalog.pins.indexOf(null)
                TextButton({ onManage(gap, null) }, Modifier.semantics { contentDescription = "Position ${gap + 1}" }) {
                    Text("+ Pin preset")
                }
            }
        }
        if (query.isNotBlank() && shown.first.isEmpty() && shown.second.isEmpty()) item {
            Hint("No matches. Try another name, category or note.")
        }
    }
    val selected = (shown.first + shown.second).find { it.key == inspecting }
    if (selected != null) key(selected.key) {
        val preset = selected.preset
        QuickDetails(position, preset, selected.held, { inspecting = null }, {
            inspecting = null
            onBuy(it)
        }, at, busy,
            manage = if (preset != null) ({ inspecting = null; onManage(null, preset.id) })
                else ({ inspecting = null; onReserves() }),
            start = { inspecting = null; onSetup() })
    } else if (inspecting != null) {
        Panel("Preset changed", { inspecting = null }) {
            Text("This item is no longer available. Review the current list.")
            Primary("Done") { inspecting = null }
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
private fun QuickRow(row: List<QuickItem>, buy: (QuickItem) -> Unit, inspect: (QuickItem) -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
        row.forEach { item ->
            Column(Modifier.weight(1f).fillMaxHeight().clip(MaterialTheme.shapes.small)
                .presetClicks({ buy(item) }, { inspect(item) })
                .semantics { item.slot?.let { contentDescription = "Position ${it + 1}" } }
                .padding(horizontal = 3.dp, vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Illustration(catalogIcon(item.preset?.icon), size = 39.dp)
                Text(item.name, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
                Text(item.preset?.let { money(it.cents) + if (item.held != null) " each" else "" } ?: "Enter amount",
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                item.held?.let {
                    Text(money(it.reserve.cents) + " left", color = LocalGastaColors.current.amount,
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
    }
    HorizontalDivider(color = LocalGastaColors.current.hairline)
}

@Composable
private fun Modifier.presetClicks(onClick: () -> Unit, inspect: (() -> Unit)?): Modifier {
    val pulse = com.ggervzsss.gasta.app.interactionFeedback(com.ggervzsss.gasta.app.Feedback.HoldMenu)
    return onPreviewKeyEvent { event ->
        val key = event.nativeKeyEvent
        if (inspect != null && key.action == KeyEvent.ACTION_DOWN && key.repeatCount == 0 &&
            (key.keyCode == KeyEvent.KEYCODE_MENU || (key.isShiftPressed && key.keyCode == KeyEvent.KEYCODE_F10))) {
            inspect()
            true
        } else false
    }.combinedClickable(
        role = Role.Button,
        onClickLabel = if (inspect != null) "Record expense" else null,
        onLongClickLabel = if (inspect != null) "Inspect preset" else null,
        onLongClick = inspect?.let { { pulse(); it() } }, onClick = onClick,
        hapticFeedbackEnabled = false,
    )
}

@Composable
internal fun PinGrid(
    catalog: Catalog,
    pins: List<String?>,
    selectedIndex: Int? = null,
    inspect: ((Preset) -> Unit)? = null,
    onSlot: (Int, Preset?) -> Unit,
) {
    val index = remember(catalog.presets) { catalog.presets.associateBy { it.id } }
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(4) { row ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                repeat(3) { column ->
                    val slot = row * 3 + column
                    val preset = index[pins[slot]]
                    val chosen = slot == selectedIndex
                    val background = if (chosen) colors.primaryContainer else colors.surface
                    val longPress: (() -> Unit)? =
                        if (inspect != null && preset != null) ({ inspect(preset) }) else null
                    Column(
                        modifier = Modifier.weight(1f).heightIn(min = 88.dp).fillMaxHeight()
                            .clip(shape).background(background)
                            .presetClicks({ onSlot(slot, preset) }, longPress)
                            .semantics {
                                if (inspect == null) selected = chosen
                                contentDescription = "Position ${slot + 1}"
                            }
                            .padding(horizontal = 3.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    ) {
                        val ink = if (chosen) colors.onPrimaryContainer else colors.onSurface
                        if (preset == null) {
                            Icon(painterResource(R.drawable.ic_plus), null, Modifier.size(22.dp), tint = colors.primary)
                        } else Illustration(catalogIcon(preset.icon), size = 38.dp)
                        Text(
                            preset?.name ?: "Pin preset", style = MaterialTheme.typography.labelMedium,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            color = if (preset != null) ink else colors.onSurfaceVariant,
                        )
                        if (preset != null) {
                            Text(money(preset.cents), style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center, color = ink)
                        }
                    }
                }
            }
            if (row < 3) HorizontalDivider(color = LocalGastaColors.current.hairline)
        }
    }
}

@Composable
internal fun PresetRow(
    item: Preset,
    catalog: Catalog,
    onClick: () -> Unit,
    onInspect: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val pin = catalog.pins.indexOf(item.id)
    val description = listOfNotNull(
        catalog.category(item.category)?.name,
        item.note.takeIf { it.isNotBlank() },
        if (pin >= 0) "Pin ${pin + 1}" else null,
    ).joinToString(" · ")
    Row(
        modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .presetClicks(onClick, onInspect).padding(vertical = 8.dp, horizontal = 4.dp).heightIn(min = 44.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Illustration(catalogIcon(item.icon))
        Column(Modifier.weight(1.6f)) {
            Text(item.name, style = MaterialTheme.typography.titleSmall)
            if (description.isNotBlank()) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        Text(item.cents.price(), Modifier.weight(1f, fill = false),
            textAlign = TextAlign.End, style = MaterialTheme.typography.titleSmall)
        if (onInspect == null) {
            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(15.dp), tint = colors.primary)
        } else {
            IconButton(onInspect) {
                Icon(painterResource(R.drawable.ic_more), "Inspect ${item.name}", tint = colors.primary)
            }
        }
    }
}
