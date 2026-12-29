package com.ggervzsss.gasta.app.presets

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun Modifier.presetClicks(onClick: () -> Unit, inspect: (() -> Unit)?): Modifier {
    val pulse = com.ggervzsss.gasta.app.settings.interactionFeedback(com.ggervzsss.gasta.app.settings.Feedback.HoldMenu)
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
                            .then(if (chosen) Modifier.border(2.dp, colors.primary, shape) else Modifier)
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
                            color = if (preset != null || chosen) ink else colors.onSurfaceVariant,
                        )
                        if (preset != null) {
                            Text(if (catalog.isArchived(preset.category)) "Paused" else money(preset.cents), style = MaterialTheme.typography.bodySmall,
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
    val price = item.cents.price()
    val stackPrice = price.length > 11 || androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f
    val description = listOfNotNull(
        if (catalog.isArchived(item.category)) "Paused" else null,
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
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.titleSmall)
            if (description.isNotBlank()) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (stackPrice) Text(price, Modifier.fillMaxWidth(), textAlign = TextAlign.End,
                style = MaterialTheme.typography.titleSmall)
        }
        if (!stackPrice) Text(price, Modifier.widthIn(max = 148.dp),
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
