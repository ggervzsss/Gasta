package com.ggervzsss.gasta.app.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.activity.readSnapshot
import com.ggervzsss.gasta.app.presets.catalogIcon
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

internal fun OpenSheet.displayName() = title.ifBlank { "Money note" }

internal fun OpenSheet.categoryLabel(catalog: Catalog) = catalog.category(category)?.name ?: category ?: "General"

internal fun OpenSheet.art() = when (category?.lowercase()) {
    "gifts" -> R.drawable.art_note_gifts
    "home" -> R.drawable.art_note_home
    "repairs" -> R.drawable.art_repair
    "shopping" -> R.drawable.art_note_shopping
    "travel" -> R.drawable.art_note_travel
    else -> R.drawable.art_note_general
}

private enum class NoteSheet { Details, Receipt, Remove }

@Composable
internal fun NoteDetails(
    id: String, latest: OpenSheet, home: Dashboard, model: GastaModel, saving: Boolean, back: () -> Unit,
    edit: () -> Unit, pin: () -> Unit, archive: () -> Unit, delete: (List<String>) -> Unit,
) {
    var deleting by rememberSaveable { mutableStateOf(false) }
    var sheet by rememberSaveable { mutableStateOf<NoteSheet?>(null) }
    var target by rememberSaveable { mutableStateOf("") }
    val snapshot = readSnapshot<List<Entry>>(home, id) {
        withContext(Dispatchers.Default) {
            model.store.dependents(id).map { it.entry }.filter { it.action is NoteItem }
                .sortedByDescending { (it.action as NoteItem).occurredAt }
        }
    }
    val rows = snapshot.value
    val note = snapshot.home.position.sheets[id] ?: latest
    val catalog = snapshot.home.position.catalog
    val busy = saving || !snapshot.current
    val events = rows.orEmpty()
    val items = remember(events) { events.map { it.action as NoteItem } }
    val close = { sheet = null }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = GastaSize.gutter)) {
        Top("Note", back) {
            if (!note.archived) IconButton(pin, enabled = !busy) {
                Icon(painterResource(R.drawable.ic_note_pin), if (note.pinned) "Unpin note" else "Pin note",
                    tint = if (note.pinned) colors.primary else colors.onSurfaceVariant)
            }
            Box {
                var options by remember(id, busy) { mutableStateOf(false) }
                IconButton({ options = true }, enabled = !busy) {
                    Icon(painterResource(R.drawable.ic_more), "Note options")
                }
                DropdownMenu(options, { options = false }) {
                    DropdownMenuItem({ Text(if (note.archived) "Restore" else "Archive") }, {
                        options = false
                        archive()
                    })
                    DropdownMenuItem({ Text("Delete note", color = colors.error) }, {
                        options = false
                        deleting = true
                    })
                }
            }
        }
        snapshot.Status()
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 15.dp)) {
            item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Illustration(note.art(), size = 68.dp)
                    Text(note.displayName(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    val amount = money(note.cents)
                    val largeAmount = amount.length > 15 || amount.length > 11 &&
                        androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f
                    Text(amount, style = if (largeAmount) MaterialTheme.typography.headlineSmall
                        else MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, color = LocalGastaColors.current.amount)
                    Text(note.categoryLabel(catalog) + note.date?.calendarDay()?.let { " · ${it.format(fullDate)}" }.orEmpty(),
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (note.description.isNotBlank()) item {
                Text(note.description, Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    style = MaterialTheme.typography.bodyLarge)
            }
            if (note.portions.isNotEmpty()) {
                item { Text("Breakdown", style = MaterialTheme.typography.titleMedium) }
                items(note.portions) { part ->
                    ContributionRow(part, money(part.cents))
                }
                item {
                    HorizontalDivider(color = LocalGastaColors.current.hairline)
                    Line("My part", money(note.mine))
                    Line("Others", money(note.cents - note.mine))
                }
            }
            // Earlier versions stored activity separately. Keep it accessible only on notes that have it.
            if (events.isNotEmpty()) item { Text("Previous entries", style = MaterialTheme.typography.titleMedium) }
            items(events, key = { it.id }) { entry ->
                val a = entry.action as NoteItem
                val cat = catalog.category(a.category)
                ActionRow(if (a.incoming) R.drawable.art_deposit else catalogIcon(cat?.icon),
                    a.contributor?.let { "From " + it } ?: cat?.name ?: "General",
                    listOfNotNull(entry.note.ifBlank { null }, if (a.receipt == null) "Note only" else null,
                        timeLabel(a.occurredAt)).joinToString(" · "),
                    (if (a.incoming) "+" else "−") + money(a.cents),
                    if (a.incoming) colors.tertiary else LocalGastaColors.current.debit, enabled = !busy) {
                    target = entry.id
                    sheet = NoteSheet.Details
                }
                HorizontalDivider(color = LocalGastaColors.current.hairline)
            }
        }
        Primary("Edit note", !busy, edit)
        Spacer(Modifier.height(12.dp))
    }
    if (deleting) Panel("Delete this note?", { deleting = false }) {
        Text(note.displayName())
        Text(if (events.isEmpty()) "Your budget and accounts will stay the same."
            else "Previous entries will be removed from this note. Recorded transactions and balances stay unchanged.")
        Primary("Confirm delete", !busy) { delete(events.map { it.id }) }
        TextButton({ deleting = false }) { Text("Cancel") }
    }
    val selected = events.find { it.id == target }
    val a = selected?.action as? NoteItem
    when (sheet) {
        NoteSheet.Receipt -> a?.receipt?.let { ReceiptPanel(model, home, it, busy, { sheet = NoteSheet.Details }) }
        NoteSheet.Remove -> if (a != null) Panel("Remove entry?", { sheet = NoteSheet.Details }) {
            Text("Remove " + money(a.cents) + " from this note. Your balances and History stay unchanged.")
            Primary("Confirm removal", !busy) {
                model.submit(home.command(remove = listOf(target), reason = "Remove note activity"), close)
            }
            TextButton({ sheet = NoteSheet.Details }) { Text("Cancel") }
        }
        NoteSheet.Details -> if (a != null) Panel("Note transaction", close) {
            MoneyHero(note.art(), a.contributor?.let { "From " + it } ?: catalog.category(a.category)?.name ?: "General", a.cents)
            Text(timeLabel(a.occurredAt))
            if (selected.note.isNotBlank()) Text(selected.note)
            if (a.used > 0) Line("Contributions used", money(a.used))
            if (a.receipt != null) Choice("View transaction") { sheet = NoteSheet.Receipt }
            if (!note.archived) {
                val linked = a.receipt != null
                if (linked) Text("Removing this entry keeps the original transaction and spending unchanged.")
                if (a.used > 0) Text("This purchase uses contributions.")
                else if (a.incoming && linked && a.cents > items.availableAt(a.occurredAt)) Text("This contribution is in use.")
                else TextButton({ sheet = NoteSheet.Remove }, enabled = !busy) {
                    Text("Remove from note", color = colors.error)
                }
            }
        }
        null -> Unit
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
