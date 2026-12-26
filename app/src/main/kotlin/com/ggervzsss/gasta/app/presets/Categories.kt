package com.ggervzsss.gasta.app.presets

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.Catalog
import com.ggervzsss.gasta.ledger.Category

/** All keys, including the three recent choices, are stable category IDs. */
@Composable
fun CategoryPicker(
    catalog: Catalog,
    recent: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
    includeArchived: Boolean = false,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val all = rememberLazyListState()
    val filtered = rememberLazyListState()
    val visible = remember(catalog.categories, includeArchived) {
        if (includeArchived) catalog.categories else catalog.categories.filterNot { it.archived }
    }
    val choices = remember(visible, query) {
        visible.filter { it.name.contains(query.trim(), ignoreCase = true) }
            .sortedBy { it.name.lowercase() }
    }
    val recents = remember(visible, recent) {
        recent.distinct().mapNotNull { id -> visible.find { it.id == id } }.take(3)
    }
    LaunchedEffect(query) { if (query.isNotBlank()) filtered.scrollToItem(0) }

    GastaSheet("Category", onDismiss) {
        SearchField(query, "Search categories") { query = it }
        LazyColumn(
            state = if (query.isBlank()) all else filtered,
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.58f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (selected != null) item {
                TextButton(onClick = { onSelect(null) }) { Text("Clear selection") }
            }
            if (query.isBlank() && recents.isNotEmpty()) item {
                Hint("Recently used", Modifier.padding(vertical = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (category in recents) {
                        val current = category.id == selected
                        val colors = MaterialTheme.colorScheme
                        Surface(
                            onClick = { onSelect(category.id) },
                            modifier = Modifier.weight(1f).semantics { this.selected = current },
                            color = if (current) colors.primaryContainer else colors.surfaceContainer,
                            contentColor = if (current) colors.onPrimaryContainer else colors.onSurface,
                            shape = MaterialTheme.shapes.medium,
                        ) {
                            Column(
                                Modifier.padding(vertical = 10.dp, horizontal = 3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                if (current) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(32.dp))
                                else Illustration(catalogIcon(category.icon), size = 32.dp)
                                Text(
                                    category.name, style = MaterialTheme.typography.labelMedium,
                                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            item {
                Hint(when {
                    choices.isEmpty() -> "No categories found"
                    query.isBlank() -> "All categories · ${choices.size}"
                    else -> "Matches · ${choices.size}"
                }, Modifier.padding(vertical = 6.dp))
            }
            items(choices, key = { it.id }) { category ->
                CategoryRow(category, category.id == selected) { onSelect(category.id) }
            }
        }
    }
}

@Composable
internal fun CategoryRow(category: Category, current: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick, shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().semantics { selected = current },
        color = if (current) colors.surfaceContainer else androidx.compose.ui.graphics.Color.Transparent,
        contentColor = colors.onSurface,
    ) {
        Row(
            Modifier.heightIn(min = 52.dp).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Illustration(catalogIcon(category.icon))
            Text(category.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (category.archived) Hint("Archived")
            if (current) Icon(painterResource(R.drawable.ic_check), "Selected", tint = colors.primary)
        }
    }
}

@Composable
internal fun SymbolPicker(value: String, onChange: (String) -> Unit) {
    Hint("Icon")
    catalogArt.entries.chunked(6).forEach { items ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            items.forEach { (name, resource) ->
                val colors = MaterialTheme.colorScheme
                val chosen = name == value
                Surface(
                    shape = MaterialTheme.shapes.small, color = if (chosen) colors.primaryContainer else colors.surface,
                    contentColor = if (chosen) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.RadioButton) { onChange(name) }
                        .semantics { selected = chosen },
                ) {
                    Box(contentAlignment = Alignment.Center) { Illustration(resource, size = 36.dp, description = name) }
                }
            }
        }
    }
}
