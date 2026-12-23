package com.ggervzsss.gasta.app.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.home.HIDDEN
import com.ggervzsss.gasta.ledger.*

internal fun OpenSheet.displayName() = title.ifBlank { "Money note" }

internal fun OpenSheet.categoryLabel(catalog: Catalog) = catalog.category(category)?.name ?: category ?: "General"

internal fun OpenSheet.art() = when (category?.lowercase()) {
    "gifts" -> R.drawable.art_note_gifts
    "home" -> R.drawable.art_note_home
    "repairs" -> R.drawable.art_note_repairs
    "shopping" -> R.drawable.art_note_shopping
    "travel" -> R.drawable.art_note_travel
    else -> R.drawable.art_note_general
}

@Composable
internal fun NoteDetails(
    note: OpenSheet, catalog: Catalog, busy: Boolean, masked: Boolean, back: () -> Unit,
    edit: () -> Unit, pin: () -> Unit, archive: () -> Unit, delete: () -> Unit,
) {
    var deleting by rememberSaveable { mutableStateOf(false) }
    fun amount(n: Long) = if (masked) HIDDEN else money(n)
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = GastaSize.gutter)) {
        Top("Note", back) {
            if (!note.archived) IconButton(pin, enabled = !busy) {
                Icon(painterResource(R.drawable.ic_note_pin), if (note.pinned) "Unpin note" else "Pin note",
                    tint = if (note.pinned) colors.primary else colors.onSurfaceVariant)
            }
            if (note.archived) TextButton(archive, enabled = !busy) { Text("Restore") }
            else IconButton(archive, enabled = !busy) {
                Icon(painterResource(R.drawable.ic_archive), "Archive", tint = colors.primary)
            }
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 15.dp)) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Illustration(note.art(), size = 68.dp)
                    Text(note.displayName(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    Text(amount(note.cents), style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, color = LocalGastaColors.current.amount)
                    Text(note.categoryLabel(catalog) + note.date?.calendarDay()?.let { " · Target ${it.format(fullDate)}" }.orEmpty(),
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (note.description.isNotBlank()) item { Text(note.description) }
            if (note.portions.isNotEmpty()) {
                item { Text("Breakdown", style = MaterialTheme.typography.titleMedium) }
                items(note.portions) { part ->
                    ContributionRow(part, amount(part.cents))
                }
                item {
                    HorizontalDivider(color = LocalGastaColors.current.hairline)
                    Line("My part", amount(note.mine))
                    Line("Others", amount(note.cents - note.mine))
                }
            }
            item { Text(noteHint, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            item { TextButton({ deleting = true }) { Text("Delete note", color = colors.error) } }
        }
        if (!masked) Primary("Edit note", !busy, edit)
        else Text("Show note amounts in Money Notes to edit this note.")
        Spacer(Modifier.height(12.dp))
    }
    if (deleting) Panel("Delete this note?", { deleting = false }) {
        Text(note.displayName())
        Text("Its breakdown will be removed too. Your budget and accounts will stay the same.")
        Primary("Confirm delete", !busy, delete)
    }
}

@Composable
internal fun ContributionRow(part: Portion, amount: String, edit: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val stack = amount.length > 15 || androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f
    val modifier = if (edit == null) Modifier else Modifier.clickable(onClick = edit)
    Row(modifier.fillMaxWidth().heightIn(min = GastaSize.touch).padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PersonInitial(part.person)
        Column(Modifier.weight(1f)) {
            Text(part.person, style = MaterialTheme.typography.titleSmall)
            if (part.source.isNotEmpty()) Text(part.source, style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant)
            if (stack) Text(amount, style = MaterialTheme.typography.titleSmall)
        }
        if (!stack) Text(amount, style = MaterialTheme.typography.titleSmall)
        if (edit != null) Icon(painterResource(R.drawable.ic_chevron), null,
            Modifier.size(GastaSize.inlineIcon), tint = colors.primary)
    }
}
