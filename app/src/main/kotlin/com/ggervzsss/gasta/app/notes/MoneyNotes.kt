package com.ggervzsss.gasta.app

import androidx.activity.compose.BackHandler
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
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.home.HIDDEN
import com.ggervzsss.gasta.app.notes.*
import com.ggervzsss.gasta.app.presets.SearchField
import com.ggervzsss.gasta.ledger.*

@Composable
fun SheetsScreen(home: Dashboard, model: GastaModel, busy: Boolean, back: () -> Unit) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var archived by rememberSaveable { mutableStateOf(false) }
    var masked by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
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
    BackHandler(selected != null || archived, onBack = exit)
    fun persist(revised: OpenSheet, after: (String) -> Unit) {
        val id = selected
        if (id == null) {
            val row = model.entry(revised)
            model.submit(home.command(add = listOf(row))) { after(row.id) }
        } else model.launchChecked {
            val original = requireNotNull(model.store.detail(id)) { "The note was removed." }
            val updated = original.entry.copy(action = revised)
            model.submit(home.command(replace = listOf(updated), reason = "Update money note")) { after(id) }
        }
    }
    if (note != null) {
        NoteDetails(note, home.position.catalog, busy, masked, exit, { editing = true },
            pin = { persist(note.copy(pinned = !note.pinned)) {} },
            archive = { persist(note.copy(archived = !note.archived)) { selected = null } },
            delete = {
                model.submit(home.command(remove = listOf(requireNotNull(selected)), reason = "Delete money note")) { selected = null }
            })
    } else {
        val found = remember(notes, query, archived) {
            notes.entries.reversed().filter { (_, item) ->
                item.archived == archived && (listOfNotNull(item.title, item.description, item.category, item.date) +
                    item.portions.flatMap { listOf(it.person, it.source) }).any { it.contains(query.trim(), ignoreCase = true) }
            }
        }
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = GastaSize.gutter)) {
            Top(if (archived) "Archived notes" else "Money Notes", exit) {
                IconButton({ masked = !masked }) {
                    Icon(painterResource(if (masked) R.drawable.ic_eye_off else R.drawable.ic_eye),
                        if (masked) "Show note amounts" else "Hide note amounts")
                }
                if (!archived) IconButton({ editing = true }) { Icon(painterResource(R.drawable.ic_plus), "New note") }
            }
            LazyColumn(state = if (archived) archiveList else activeList, contentPadding = PaddingValues(bottom = 20.dp)) {
                item {
                    SearchField(query, "Search notes, people or sources") { query = it }
                    if (found.isEmpty()) StatusMessage(R.drawable.art_menu_money_notes,
                        if (query.isNotBlank()) "No matching notes" else if (archived) "No archived notes" else "Keep a money note",
                        if (query.isNotBlank()) "Try a different name or source." else noteHint) {
                        if (!archived) Primary("Create a note") { editing = true }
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
                        NoteRow(item, home.position.catalog, masked) { selected = id }
                        HorizontalDivider(color = LocalGastaColors.current.hairline)
                    }
                }
                if (!archived) item {
                    TextButton({ archived = true; query = "" }, Modifier.fillMaxWidth()) {
                        Icon(painterResource(R.drawable.ic_archive), null, Modifier.size(GastaSize.inlineIcon))
                        Spacer(Modifier.width(6.dp))
                        Text("Archived notes")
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
private fun NoteRow(note: OpenSheet, catalog: Catalog, masked: Boolean, select: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val n = note.portions.size
    Surface(select, Modifier.fillMaxWidth(), color = colors.surface) {
        Row(Modifier.heightIn(min = 80.dp).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Illustration(note.art(), 46.dp)
            Column(Modifier.weight(1f)) {
                Text(note.displayName(), style = MaterialTheme.typography.titleMedium)
                Text(note.categoryLabel(catalog) + when (n) { 0 -> ""; 1 -> " · 1 entry"; else -> " · $n entries" },
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Column(Modifier.widthIn(max = 124.dp), horizontalAlignment = Alignment.End) {
                Text(if (masked) HIDDEN else money(note.cents), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
                note.date?.calendarDay()?.let { Text(it.format(shortDate), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
            }
        }
    }
}
