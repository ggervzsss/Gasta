package com.ggervzsss.gasta.app.presets

import com.ggervzsss.gasta.app.Primary
import com.ggervzsss.gasta.app.GastaSheet
import androidx.activity.compose.BackHandler
import com.ggervzsss.gasta.app.Top
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.ggervzsss.gasta.app.design.Illustration
import com.ggervzsss.gasta.app.design.catalogArt
import com.ggervzsss.gasta.ledger.Catalog
import com.ggervzsss.gasta.ledger.Category
import com.ggervzsss.gasta.ledger.newId

/** All keys, including the three recent choices, are stable category IDs. */
@Composable
fun CategoryPicker(
    catalog: Catalog,
    recent: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val all = rememberLazyListState()
    val filtered = rememberLazyListState()
    val choices = remember(catalog.categories, query) {
        catalog.categories.filter { it.name.contains(query.trim(), ignoreCase = true) }
            .sortedBy { it.name.lowercase() }
    }
    val recents = remember(catalog.categories, recent) {
        recent.distinct().mapNotNull(catalog::category).take(3)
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
                                else Illustration(catalogIcon(category.icon), 32.dp)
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
                    Box(contentAlignment = Alignment.Center) { Illustration(resource, 36.dp, description = name) }
                }
            }
        }
    }
}

@Composable
internal fun CategoryEditor(
    catalog: Catalog,
    original: Category?,
    onBack: () -> Unit,
    busy: Boolean,
    model: com.ggervzsss.gasta.app.GastaModel,
    home: com.ggervzsss.gasta.ledger.Dashboard,
    save: (Catalog) -> Unit,
) {
    val id = rememberSaveable { original?.id ?: newId() }
    var name by rememberSaveable { mutableStateOf(original?.name.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(original?.icon ?: "category") }
    var reassign by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var confirmClose by rememberSaveable { mutableStateOf(false) }
    val dirty = name != original?.name.orEmpty() || icon != (original?.icon ?: "category")
    val duplicate = catalog.categories.any { it.id != id && it.name.trim().equals(name.trim(), ignoreCase = true) }
    val leave = { if (dirty) confirmClose = true else onBack() }
    BackHandler(onBack = leave)
    Top(if (original == null) "New category" else "Edit category", leave)
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = name, onValueChange = { name = it }, modifier = Modifier.fillMaxWidth(),
            label = { Text("Category name") }, singleLine = true,
            isError = duplicate, shape = MaterialTheme.shapes.medium,
        )
        if (duplicate) Text("Category already exists.", color = MaterialTheme.colorScheme.error)
        SymbolPicker(icon) { icon = it }
        if (original != null) Hint("Changes apply to future entries. Previous receipts keep their saved details.")
        Primary("Save category", !busy && dirty && name.isNotBlank() && !duplicate) {
            val item = Category(id, name.trim(), icon)
            val items = if (original == null) catalog.categories + item
                else catalog.categories.map { if (it.id == id) item else it }
            save(catalog.copy(categories = items))
        }
        if (original != null) {
            TextButton({ reassign = true }, enabled = !busy && !dirty) { Text("Reclassify previous expenses") }
            TextButton({ deleting = true }, enabled = !busy) {
                Text("Delete category", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (reassign && original != null) Reclassify(model, home, original, busy, { reassign = false }, onBack)
    if (deleting) {
        val affected = catalog.presets.count { it.category == id }
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete ${original?.name}?") },
            text = { Text("Previous receipts remain. This removes the category from $affected presets.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    save(catalog.copy(
                        categories = catalog.categories.filterNot { it.id == id },
                        presets = catalog.presets.map { if (it.category == id) it.copy(category = null) else it },
                    ))
                }) { Text("Delete") }
            },
            dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } },
        )
    }
    if (confirmClose) DiscardDialog(onBack) { confirmClose = false }
}
