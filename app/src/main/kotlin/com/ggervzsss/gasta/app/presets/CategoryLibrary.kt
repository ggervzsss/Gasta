package com.ggervzsss.gasta.app.presets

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
import com.ggervzsss.gasta.app.history.HistoryFilter
import com.ggervzsss.gasta.app.settings.DividerLine
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun CategoryLibrary(
    home: Dashboard, model: GastaModel, busy: Boolean, back: () -> Unit,
    onSave: (Catalog, () -> Unit) -> Unit, history: (HistoryFilter) -> Unit,
) {
    val catalog = home.position.catalog
    var archived by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val count = catalog.categories.count { it.archived }
    val matches = catalog.categories.filter { it.archived == archived && it.name.contains(query.trim(), true) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().imePadding().padding(horizontal = GastaSize.gutter)) {
            Top("Categories", back) {
                if (!archived) IconButton({ editing = "" }, Modifier.guide(Tour.Types)) {
                    Icon(painterResource(R.drawable.ic_plus), "New category")
                }
            }
            OptionStrip(listOf("Active", "Archived ($count)"), if (archived) 1 else 0) {
                archived = it == 1
                query = ""
            }
            Spacer(Modifier.height(10.dp))
            SearchField(query, "Search categories") { query = it }
            key(archived) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 10.dp)) {
                    if (matches.isEmpty()) item {
                        Hint(when {
                            query.isNotBlank() -> "No categories found"
                            archived -> "Archived categories will appear here. You can restore them anytime."
                            else -> "Add a category, restore one from Archived or use General."
                        })
                    }
                    items(matches, key = { it.id }) { c ->
                        val linked = catalog.presets.count { it.category == c.id }
                        val detail = when {
                            archived -> "Restore"
                            linked == 0 -> null
                            linked == 1 -> "1 preset"
                            else -> "$linked presets"
                        }
                        ActionRow(catalogIcon(c.icon), c.name, value = detail) { editing = c.id }
                        DividerLine()
                    }
                }
            }
        }
    }
    editing?.let { id ->
        val initial = remember(id) { catalog }
        val close = { editing = null }
        val save: (Catalog) -> Unit = { next -> onSave(next, close) }
        val category = catalog.category(id)
        when {
            catalog != initial || (id.isNotEmpty() && category == null) ->
                Panel("Review changes", close) { Text("Categories changed. Reopen the item to see the latest details.") }
            category?.archived == true -> ArchiveDialog(catalog, category, busy, close, save)
            else -> CategoryEditor(catalog, category, close, busy, model, home, save, history)
        }
    }
}

@Composable
private fun ArchiveDialog(
    catalog: Catalog, category: Category, busy: Boolean, dismiss: () -> Unit, save: (Catalog) -> Unit,
) {
    val restore = category.archived
    val verb = if (restore) "Restore" else "Archive"
    val count = catalog.presets.count { it.category == category.id }
    val presets = if (count == 1) "1 linked preset" else "$count linked presets"
    val message = buildString {
        if (restore) {
            append("You can choose this category for new expenses again.")
            if (count > 0) append(" $presets will return to Quick Add.")
        } else {
            append("Hide this category from new entries. History, Analytics, existing bills, loans and money set aside stay intact.")
            if (count > 0) append(" $presets will pause. Restore this category or edit the linked presets to use them again. Pins stay in place.")
        }
    }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("$verb ${category.name}?") },
        text = { Text(message) },
        confirmButton = {
            TextButton({ save(catalog.setArchived(category.id, !restore)) }, enabled = !busy) { Text(verb) }
        },
        dismissButton = { TextButton(dismiss) { Text("Cancel") } },
    )
}

@Composable
private fun CategoryEditor(
    catalog: Catalog,
    original: Category?,
    onBack: () -> Unit,
    busy: Boolean,
    model: GastaModel,
    home: Dashboard,
    save: (Catalog) -> Unit,
    history: (HistoryFilter) -> Unit,
) {
    val id = rememberSaveable { original?.id ?: newId() }
    var name by rememberSaveable { mutableStateOf(original?.name.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(original?.icon ?: "category") }
    var reassign by rememberSaveable { mutableStateOf(false) }
    var archiving by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var confirmClose by rememberSaveable { mutableStateOf(false) }
    val dirty = name != original?.name.orEmpty() || icon != (original?.icon ?: "category")
    val duplicate = catalog.categories.find { it.id != id && it.name.trim().equals(name.trim(), ignoreCase = true) }
    val leave = { if (dirty) confirmClose = true else onBack() }
    Panel(if (original == null) "New category" else "Edit category", leave) {
        Input("Category name", name, { name = it })
        if (duplicate != null) Text(
            if (duplicate.archived) "Restore this category from Archived." else "Category already exists.",
            color = MaterialTheme.colorScheme.error,
        )
        SymbolPicker(icon) { icon = it }
        if (original != null) Hint("Changes apply to future entries. Previous receipts keep their saved details.")
        Primary("Save category", !busy && dirty && name.isNotBlank() && duplicate == null) {
            val item = Category(id, name.trim(), icon)
            val items = if (original == null) catalog.categories + item
                else catalog.categories.map { if (it.id == id) item else it }
            save(catalog.copy(categories = items))
        }
        if (original != null) {
            TextButton({ archiving = true }, enabled = !busy && !dirty) { Text("Archive category") }
            TextButton({ reassign = true }, enabled = !busy && !dirty) { Text("Reclassify previous expenses") }
            TextButton({ deleting = true }, enabled = !busy) {
                Text("Delete category", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (archiving && original != null) ArchiveDialog(catalog, original, busy, { archiving = false }, save)
    if (reassign && original != null) Reclassify(model, home, original, busy, { reassign = false }, onBack, history)
    if (deleting) {
        val affected = catalog.presets.count { it.category == id }
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete ${original?.name}?") },
            text = { Text("This unlinks $affected presets. Past expenses may lose their category label. Archive instead to keep those links.") },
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
