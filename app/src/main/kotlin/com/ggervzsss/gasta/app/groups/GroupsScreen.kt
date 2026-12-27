package com.ggervzsss.gasta.app.groups

import androidx.activity.compose.BackHandler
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
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.ledger.*

private data class GroupRow(val id: String, val book: GroupBook) {
    private val net = book.balances()
    val amount = net[book.owner] ?: 0L
    val settled = book.purchases.isNotEmpty() && net.values.all { it == 0L }
    val archived = book.definition.archived
}

@Composable
fun GroupsScreen(home: Dashboard, model: GastaModel, busy: Boolean, back: () -> Unit) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var archived by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val activeList = rememberLazyListState()
    val archivedList = rememberLazyListState()
    val groups = home.position.groups
    val active = groups[selected]
    val exit = {
        if (selected != null) selected = null
        else if (archived) archived = false
        else back()
    }
    BackHandler(active != null || archived, onBack = exit)
    if (active != null) {
        key(selected) { GroupPage(requireNotNull(selected), active, home, model, busy, exit) }
        return
    }
    val rows = remember(groups) { groups.map { (id, book) -> GroupRow(id, book) }.asReversed() }
    val visible = remember(rows, query, archived) { rows.filter {
        it.archived == archived && (it.book.definition.title.contains(query.trim(), true) ||
            it.book.members.any { person -> person.name.contains(query.trim(), true) })
    } }
    val current = rows.filterNot { it.archived }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = GastaSize.gutter)) {
        Top(if (archived) "Archived groups" else "Groups", exit) {
            if (!archived) IconButton({ adding = true }, Modifier.guide(Tour.Shared)) { Icon(painterResource(R.drawable.ic_plus), "New group") }
        }
        LazyColumn(state = if (archived) archivedList else activeList, contentPadding = PaddingValues(bottom = 20.dp)) {
            item {
                if (!archived) Row(Modifier.padding(vertical = 16.dp)) {
                    @Composable fun total(label: String, amount: Long) {
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                            Text(money(kotlin.math.abs(amount)), style = MaterialTheme.typography.headlineSmall,
                                color = if (amount < 0) LocalGastaColors.current.debit else LocalGastaColors.current.amount,
                                textAlign = TextAlign.Center, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                    total("Owed to me", current.map { it.amount.coerceAtLeast(0) }.total())
                    total("I owe", current.map { it.amount.coerceAtMost(0) }.total())
                }
                HorizontalDivider(color = LocalGastaColors.current.hairline)
                Spacer(Modifier.height(14.dp))
                SearchField(query, "Search groups or people") { query = it }
                if (visible.isEmpty()) StatusMessage(R.drawable.art_menu_groups,
                    if (query.isNotBlank()) "No matching groups" else if (archived) "No archived groups" else "Share an expense",
                    if (query.isNotBlank()) "Try another group or member name." else "Track who paid and how much each person owes.") {
                    if (!archived) Primary("Create a group") { adding = true }
                }
            }
            for (settled in listOf(false, true)) {
                val subset = visible.filter { it.settled == settled }
                if (subset.isEmpty()) continue
                item {
                    Text(if (settled) "Settled" else if (archived) "Archived" else "Active groups",
                        Modifier.padding(vertical = 16.dp), style = MaterialTheme.typography.titleMedium)
                }
                items(subset, key = { it.id }) { row ->
                    GroupSummaryRow(row) { selected = row.id }
                    HorizontalDivider(color = LocalGastaColors.current.hairline)
                }
            }
            if (!archived) item { ArchiveLink("Archived groups") { archived = true; query = "" } }
        }
    }
    if (adding) GroupEditor(null, home, model, busy, { adding = false }) { selected = it; adding = false; query = "" }
}

@Composable
private fun GroupSummaryRow(row: GroupRow, select: () -> Unit) {
    val book = row.book
    val n = book.purchases.size
    val total = row.amount
    Surface(select, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.heightIn(min = 80.dp).padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Illustration(book.definition.icon.art, size = 46.dp)
            Column(Modifier.weight(1f)) {
                Text(book.definition.title, style = MaterialTheme.typography.titleMedium)
                Text("${book.members.size} people · $n " + if (n == 1) "expense" else "expenses",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.widthIn(max = 120.dp), horizontalAlignment = Alignment.End) {
                Text(if (row.settled) "Settled" else money(if (book.owner == null) book.total else kotlin.math.abs(total)),
                    style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End,
                    color = if (total < 0) LocalGastaColors.current.debit else LocalGastaColors.current.amount)
                if (!row.settled) Text(when {
                    book.owner == null -> "Group total"
                    total < 0 -> "You owe"
                    total > 0 -> "Owed to you"
                    else -> "Your balance"
                }, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
