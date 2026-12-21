package com.ggervzsss.gasta.app.presets

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import com.ggervzsss.gasta.ledger.Catalog
import com.ggervzsss.gasta.ledger.Position
import com.ggervzsss.gasta.ledger.Preset
import com.ggervzsss.gasta.ledger.money
import com.ggervzsss.gasta.ledger.quote

@Composable
fun QuickPanel(
    position: Position,
    onBuy: (Preset, Long, Boolean) -> Unit,
    onManage: (Int?,String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val catalog = position.catalog
    var query by rememberSaveable { mutableStateOf("") }
    var inspecting by rememberSaveable { mutableStateOf<String?>(null) }
    val matches = remember(catalog, query) { catalog.search(query) }
    val inspect: (Preset) -> Unit = { inspecting = it.id }
    val buy: (Preset) -> Unit = {
        val preview = position.quote(it.id, it.cents, it.category)
        if (position.cashDay == null || preview.confirm || preview.after < 0) inspect(it)
        else onBuy(it, it.cents, false)
    }
    val pins = catalog.pins
    val gridState = rememberLazyListState()
    val searchState = rememberLazyListState()
    LaunchedEffect(query) { if (query.isNotBlank()) searchState.scrollToItem(0) }

    Column(modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(10.dp))
        SearchField(query, if (catalog.presets.isEmpty()) "Search presets" else "Search all ${catalog.presets.size} presets") { query = it }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                if (query.isBlank()) "Pinned · ${pins.count { it != null }}/12" else "Results · ${matches.size}",
                style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f),
            )
            Text(
                if (position.cashDay == null) "No cash budget" else "${position.available.price()} available",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1.25f, fill = false),
            )
            TextButton({ onManage(null,null) }) { Text("Manage") }
        }
        LazyColumn(
            modifier = Modifier.weight(1f), state = if (query.isBlank()) gridState else searchState,
            verticalArrangement = Arrangement.spacedBy(7.dp), contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            if (query.isBlank()) {
                if (catalog.presets.isEmpty()) item {
                    Hint("Create a preset for a regular expense, then pin it to any position.")
                }
                item {
                    PinGrid(
                        catalog = catalog, pins = pins, inspect = inspect,
                        onSlot = { slot, item -> if (item == null) onManage(slot,null) else buy(item) },
                    )
                }
            } else {
                if (matches.isEmpty()) item { Hint("No matching presets. Try a category or a word in the note.") }
                items(matches, key = { it.id }) {
                    PresetRow(it, catalog, onClick = { buy(it) }, onInspect = { inspect(it) })
                }
            }
            if (matches.isNotEmpty()) item {
                Hint("Tap to record · Hold for details", Modifier.padding(vertical = 6.dp))
            }
        }
    }
    catalog.presets.firstOrNull { it.id == inspecting }?.let { preset ->
        PresetDetails(
            position = position, preset = preset, dismiss = { inspecting = null },
            onBuy = { item, cents, confirm -> inspecting = null; onBuy(item, cents, confirm) },
            manage = { inspecting = null; onManage(null,preset.id) },
        )
    }
}

private fun Modifier.presetClicks(onClick: () -> Unit, inspect: (() -> Unit)?): Modifier =
    onPreviewKeyEvent { event ->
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
        onLongClick = inspect, onClick = onClick,
        hapticFeedbackEnabled = false,
    )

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
                    val background = when {
                        chosen -> colors.primaryContainer
                        preset == null -> colors.surface
                        else -> colors.surfaceContainer
                    }
                    val longPress: (() -> Unit)? =
                        if (inspect != null && preset != null) ({ inspect(preset) }) else null
                    Column(
                        modifier = Modifier.weight(1f).heightIn(min = 88.dp).fillMaxHeight()
                            .clip(shape).background(background)
                            .then(if (preset == null) Modifier.border(1.dp, colors.outlineVariant, shape) else Modifier)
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
                        Icon(
                            painterResource(if (preset == null) R.drawable.ic_plus else catalogIcon(preset.icon)),
                            null, Modifier.size(20.dp), tint = if (chosen) ink else colors.primary,
                        )
                        Text(
                            preset?.name ?: "Pin preset", style = MaterialTheme.typography.labelMedium,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            color = if (preset != null) ink else colors.onSurfaceVariant,
                        )
                        if (preset != null) {
                            Text(preset.cents.price(), style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center, color = ink)
                        }
                    }
                }
            }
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
        Surface(color = colors.surfaceContainer, shape = MaterialTheme.shapes.small) {
            Icon(painterResource(catalogIcon(item.icon)), null,
                Modifier.padding(9.dp).size(20.dp), tint = colors.primary)
        }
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
