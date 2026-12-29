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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.activity.readSnapshot
import com.ggervzsss.gasta.app.presets.catalogIcon
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.app.shared.*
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

private enum class NoteSheet { Add, Expense, Receive, Funds, Link, Review, Details, Receipt, Remove }

@Composable
internal fun NoteDetails(
    id: String, latest: OpenSheet, home: Dashboard, model: GastaModel, saving: Boolean, back: () -> Unit,
    edit: () -> Unit, pin: () -> Unit, archive: () -> Unit, delete: (List<String>) -> Unit,
) {
    var deleting by rememberSaveable { mutableStateOf(false) }
    var sheet by rememberSaveable { mutableStateOf<NoteSheet?>(null) }
    var target by rememberSaveable { mutableStateOf("") }
    val snapshot = readSnapshot<List<Entry>>(home, id) {
        model.store.dependents(id).map { it.entry }.filter { it.action is NoteItem }
            .sortedByDescending { (it.action as NoteItem).occurredAt }
    }
    val rows = snapshot.value
    val note = snapshot.home.position.sheets[id] ?: latest
    val catalog = snapshot.home.position.catalog
    val busy = saving || !snapshot.current
    val events = rows.orEmpty()
    val items = remember(events) { events.map { it.action as NoteItem } }
    val totals = remember(items) { items.noteTotals() }
    val close = { sheet = null }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = GastaSize.gutter)) {
        Top("Money Notes", back) {
            IconButton(edit, enabled = !busy) { Icon(painterResource(R.drawable.ic_edit), "Edit note") }
            if (!note.archived) IconButton(pin, enabled = !busy) {
                Icon(painterResource(R.drawable.ic_note_pin), if (note.pinned) "Unpin note" else "Pin note",
                    tint = if (note.pinned) colors.primary else colors.onSurfaceVariant)
            }
            if (note.archived) TextButton(archive, enabled = !busy) { Text("Restore") }
            else IconButton(archive, enabled = !busy) {
                Icon(painterResource(R.drawable.ic_archive), "Archive", tint = colors.primary)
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
                    Text(note.categoryLabel(catalog) + note.date?.calendarDay()?.let { " · Target ${it.format(fullDate)}" }.orEmpty(),
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                if (rows == null) {
                    Box(Modifier.fillMaxWidth().heightIn(min = 130.dp), contentAlignment = Alignment.Center) {
                        if (!snapshot.failed) LoadingStatus("Reading transactions")
                    }
                    return@item
                }
                val over = totals.spent > note.cents
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1.2f)) {
                        Text("Spent", style = MaterialTheme.typography.bodySmall)
                        Text(money(totals.spent) + " of " + money(note.cents),
                            style = MaterialTheme.typography.titleMedium, color = LocalGastaColors.current.amount)
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text(if (over) "Over target" else "Remaining", style = MaterialTheme.typography.bodySmall)
                        Text(money(kotlin.math.abs(note.cents - totals.spent)), style = MaterialTheme.typography.titleMedium,
                            color = if (over) LocalGastaColors.current.debit else colors.onSurface)
                    }
                }
                LinearProgressIndicator(progress = { (totals.spent.toFloat() / note.cents).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                DetailField("Contributions received", money(totals.received)) { if (!busy) sheet = NoteSheet.Funds }
            }
            if (note.description.isNotBlank()) item { Text(note.description) }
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
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Activity", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (!note.archived) TextButton({ sheet = NoteSheet.Link }, enabled = !busy) { Text("Link existing") }
                }
                if (rows != null && events.isEmpty()) Text("No transactions yet.", color = colors.onSurfaceVariant)
            }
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
            item { TextButton({ deleting = true }, enabled = !busy) { Text("Delete note", color = colors.error) } }
        }
        if (!note.archived) Primary("+ Add transaction", !busy) { sheet = NoteSheet.Add }
        Spacer(Modifier.height(12.dp))
    }
    if (deleting) Panel("Delete this note?", { deleting = false }) {
        Text(note.displayName())
        Text("Remove the plan and note activity. Recorded transactions, balances and spending stay unchanged.")
        Primary("Confirm delete", !busy) { delete(events.map { it.id }) }
        TextButton({ deleting = false }) { Text("Cancel") }
    }
    val selected = events.find { it.id == target }
    val a = selected?.action as? NoteItem
    when (sheet) {
        NoteSheet.Add -> Panel("Add transaction", close) {
            ActionRow(R.drawable.art_receipt, "Record expense", "Add a purchase to this note") { sheet = NoteSheet.Expense }
            ActionRow(R.drawable.art_deposit, "Receive contribution", "Record money from someone") { sheet = NoteSheet.Receive }
            ActionRow(R.drawable.art_menu_history, "Link existing", "Choose a transaction from History") { sheet = NoteSheet.Link }
        }
        NoteSheet.Expense, NoteSheet.Receive -> NoteTransaction(id, sheet == NoteSheet.Receive, items, home, model,
            busy, close, close)
        NoteSheet.Funds -> Panel("Contributions received", close) {
            events.forEach { entry ->
                val incoming = entry.action as NoteItem
                if (incoming.incoming) ActionRow(R.drawable.art_deposit, "From " + incoming.contributor,
                    timeLabel(incoming.occurredAt), money(incoming.cents), colors.tertiary) {
                    target = entry.id
                    sheet = NoteSheet.Details
                }
            }
            Line("Received", money(totals.received))
            Line("Note only", money(totals.received - totals.tracked))
            Line("Used for purchases", money(totals.used))
            MoneyTotal("Available to use", totals.available)
            Text("Only contributions recorded in a balance can cover purchases.")
        }
        NoteSheet.Link -> LinkPicker(home, model, close, contributions = true) {
            target = it.entry.id
            sheet = NoteSheet.Review
        }
        NoteSheet.Review -> ReviewNoteLink(id, target, totals, home, model, busy, { sheet = NoteSheet.Link }, close)
        NoteSheet.Receipt -> a?.receipt?.let { ReceiptPanel(model, home, it, busy, { sheet = NoteSheet.Details }) }
        NoteSheet.Remove -> if (a != null) Panel(if (a.receipt == null) "Remove entry?" else "Unlink transaction?", { sheet = NoteSheet.Details }) {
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
                if (linked) Text("Unlinking keeps the original transaction and its effect on spending.")
                if (a.used > 0) Text("Keep this link while the purchase uses contributions.")
                else if (a.incoming && linked && a.cents > items.availableAt(a.occurredAt)) Text("This contribution is in use.")
                else TextButton({ sheet = NoteSheet.Remove }, enabled = !busy) {
                    Text(if (linked) "Unlink transaction" else "Remove from note", color = colors.error)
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
