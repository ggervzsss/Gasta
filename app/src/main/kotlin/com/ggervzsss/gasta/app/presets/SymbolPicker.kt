package com.ggervzsss.gasta.app.presets

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.Category
import com.ggervzsss.gasta.ledger.StarterCatalog

// An offer in the editor only. Old catalogs, custom choices and snapshots remain untouched.
internal fun categoryIconSuggestion(name: String): String? {
    val label = name.trim()
    return when (label.lowercase()) {
        "bills" -> "bill"
        "shopping" -> "store"
        "repairs" -> "repair"
        "lpg" -> "lpg"
        "jeepney" -> "jeepney"
        "tricycle" -> "tricycle"
        else -> StarterCatalog.Illustrated.categories.find { it.name.equals(label, true) }?.icon
    }
}

internal fun presetIconSuggestion(name: String, note: String, category: Category?): String? =
    purposeIcon(name) ?: purposeIcon(note) ?: category?.icon

@Composable
internal fun SymbolPicker(value: String, suggestion: String?, onChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.small
    val current = catalogSymbols.find { it.key == value }
    val offer = catalogSymbols.find { it.key == suggestion && it.key != value }
    Hint(current?.let { "Icon · ${it.label}" } ?: "Icon")
    if (offer != null) {
        Choice("Use ${offer.label}", leading = { Illustration(offer.art, size = 36.dp) }) {
            onChange(offer.key)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = (maxWidth / GastaSize.touch).toInt().coerceIn(1, 6)
        Column(Modifier.selectableGroup()) {
            catalogSymbols.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { symbol ->
                        val chosen = symbol.key == value
                        Surface(
                            shape = shape,
                            color = if (chosen) colors.primaryContainer else Color.Transparent,
                            modifier = Modifier.weight(1f).heightIn(min = GastaSize.touch)
                                .then(if (chosen) Modifier.border(2.dp, colors.primary, shape) else Modifier)
                                .clip(shape)
                                .selectable(chosen, role = Role.RadioButton) { onChange(symbol.key) },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Illustration(symbol.art, size = 36.dp, description = symbol.label)
                            }
                        }
                    }
                    if (row.size < columns) Spacer(Modifier.weight((columns - row.size).toFloat()))
                }
            }
        }
    }
}
