package com.ggervzsss.gasta.app.notes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.ledger.*

@Composable
fun SheetsScreen(home: Dashboard, model: GastaModel, busy: Boolean, back: () -> Unit) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var archived by rememberSaveable { mutableStateOf(false) }
    var currentSearch by rememberSaveable { mutableStateOf("") }
    var archiveSearch by rememberSaveable { mutableStateOf("") }
    val notes = home.position.sheets
    val note = notes[selected]
    val activeList = rememberLazyListState()
    val archiveList = rememberLazyListState()
    val exit = {
        when {
            selected != null -> selected = null
            archived -> archived = false
            else -> back()
        }
    }
    fun persist(revised: OpenSheet, after: (String) -> Unit) {
        val id = selected
        if (id == null) {
            val row = model.entry(revised)
            model.submit(home.command(add = listOf(row))) { after(row.id) }
        } else model.launchChecked {
            val original = requireNotNull(model.store.detail(id)) { "The note was removed." }
            val updated = original.entry.copy(action = revised)
            val command = home.command(replace = listOf(updated), reason = "Update money note")
            model.organize(command, original) { if (selected == id) after(id) }
        }
    }
    NestedPages(recordPath(archived, selected?.takeIf { it in notes }), exit) { entry ->
        val inArchive = entry == RecordPage.Archive
        val query = if (inArchive) archiveSearch else currentSearch
        if (entry is RecordPage.Detail) {
            val shown = notes[entry.id] ?: return@NestedPages
            NoteDetails(entry.id, shown, home, model, busy, exit, { editing = true },
                pin = { persist(shown.copy(pinned = !shown.pinned)) {} },
                archive = { persist(shown.copy(archived = !shown.archived)) { selected = null } },
                delete = { entries ->
                    model.submit(home.command(remove = entries + requireNotNull(selected), reason = "Delete money note")) { selected = null }
                })
        } else {
            val found = remember(notes, query, inArchive) {
                notes.entries.reversed().filter { (_, item) ->
                    item.archived == inArchive && (listOfNotNull(item.title, item.description, item.category, item.date) +
                        item.portions.flatMap { listOf(it.person, it.source) }).any { it.contains(query.trim(), ignoreCase = true) }
                }
            }
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = GastaSize.gutter)) {
                Top(if (inArchive) "Archived notes" else "Money Notes", exit) {
                    if (!inArchive) IconButton({ editing = true }, Modifier.guide(Tour.Notes)) { Icon(painterResource(R.drawable.ic_plus), "New note") }
                }
                LazyColumn(state = if (inArchive) archiveList else activeList, contentPadding = PaddingValues(bottom = 20.dp)) {
                    item {
                        SearchField(query, "Search notes, people or sources") { if (inArchive) archiveSearch = it else currentSearch = it }
                        if (found.isEmpty()) StatusMessage(R.drawable.art_menu_money_notes,
                            if (query.isNotBlank()) "No matching notes" else if (inArchive) "No archived notes" else "Keep a money note",
                            when {
                                query.isNotBlank() -> "Try a different name or source."
                                inArchive -> "Notes you archive will appear here."
                                notes.isNotEmpty() -> "You can restore a note from Archived notes."
                                else -> "Notes don’t affect your budget or account balances."
                            }) {
                            if (!inArchive) Primary("Create a note") { editing = true }
                        }
                    }
                    for (pin in listOf(true, false)) {
                        val rows = found.filter { it.value.pinned == pin }
                        if (rows.isEmpty()) continue
                        item {
                            Text(if (pin) "Pinned" else "Recent", Modifier.padding(vertical = 18.dp),
                                style = MaterialTheme.typography.titleMedium)
                        }
                        items(rows, key = { it.key }) { (id, item) ->
                            NoteRow(item, home.position.catalog) { selected = id }
                            HorizontalDivider(color = LocalGastaColors.current.hairline)
                        }
                    }
                    if (!inArchive) item {
                        ArchiveLink("Archived notes") { archived = true; archiveSearch = "" }
                    }
                }
            }
        }
    }
    if (editing) NoteEditor(note, busy, { editing = false }) { revised ->
        persist(revised) { selected = it; editing = false }
    }
}

@Composable
private fun NoteRow(note: OpenSheet, catalog: Catalog, select: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val n = note.portions.size
    val amount = money(note.cents)
    val stack = amount.length > 15 || androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f
    Surface(select, Modifier.fillMaxWidth(), color = colors.surface) {
        Row(Modifier.heightIn(min = 80.dp).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Illustration(note.art(), size = 46.dp)
            Column(Modifier.weight(1f)) {
                Text(note.displayName(), style = MaterialTheme.typography.titleMedium)
                Text(note.categoryLabel(catalog) + when (n) { 0 -> ""; 1 -> " · 1 entry"; else -> " · $n entries" },
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                if (stack) {
                    Text(amount, style = MaterialTheme.typography.titleSmall)
                    note.date?.calendarDay()?.let { Text(it.format(shortDate), style = MaterialTheme.typography.bodySmall) }
                }
            }
            if (!stack) Column(Modifier.widthIn(max = 124.dp), horizontalAlignment = Alignment.End) {
                Text(amount, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
                note.date?.calendarDay()?.let { Text(it.format(shortDate), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
            }
        }
    }
}
