package com.ggervzsss.gasta.app.groups

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import com.ggervzsss.gasta.app.shared.LinkPicker
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.*
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.ledger.*

private enum class GroupSheet { Options, Edit, Link, Review, Expense, Summary, Member, Settle, Inspect, Settlement }

@Composable
internal fun GroupPage(id: String, latest: GroupBook, home: Dashboard, model: GastaModel, saving: Boolean, back: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var sheet by rememberSaveable { mutableStateOf<GroupSheet?>(null) }
    var target by rememberSaveable { mutableStateOf("") }
    var payer by rememberSaveable { mutableStateOf<String?>(null) }
    var receiver by rememberSaveable { mutableStateOf<String?>(null) }
    val activity = rememberLazyListState()
    val balances = rememberLazyListState()
    val snapshot = readSnapshot<List<Posted>>(home, id) {
        model.store.dependents(id).sortedWith(compareByDescending<Posted> { it.entry.at }.thenByDescending { it.sequence })
    }
    val book = snapshot.home.position.groups[id] ?: latest
    val rows = snapshot.value
    val busy = saving || !snapshot.current
    val group = book.definition
    val shares = remember(book) { book.share() }
    val net = remember(book) { book.balances() }
    val suggestions = remember(book) { book.suggestions() }
    val close = { sheet = null }
    fun settle(pair: Suggestion?) {
        if (busy) return
        payer = pair?.from
        receiver = pair?.to
        sheet = GroupSheet.Settle
    }
    fun inspect(row: Posted) {
        if (busy) return
        target = row.entry.id
        sheet = if (row.entry.action is Settlement) GroupSheet.Settlement else GroupSheet.Inspect
    }
    fun finish() {
        close()
        tab = 0
        activity.requestScrollToItem(0)
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = GastaSize.gutter)) {
        androidx.activity.compose.BackHandler(tab != 0) { tab = 0 }
        Top(group.title, { if (tab != 0) tab = 0 else back() }) {
            IconButton({ sheet = GroupSheet.Options }, enabled = !busy) { Icon(painterResource(R.drawable.ic_more), "Group options") }
        }
        snapshot.Status()
        LazyColumn(Modifier.weight(1f), state = if (tab == 0) activity else balances,
            contentPadding = PaddingValues(bottom = 12.dp)) {
            item {
                GroupHero(book, net, shares) { sheet = GroupSheet.Summary }
            }
            if (tab == 0) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton({ tab = 1 }) { Text("Balances") }
                        Spacer(Modifier.weight(1f))
                        if (suggestions.isNotEmpty() && !group.archived) TextButton({ settle(null) }) { Text("Settle up") }
                    }
                }
                items(suggestions) { pair ->
                    val who = if (pair.from == book.owner) pair.to else pair.from
                    val label = when (book.owner) {
                        pair.from -> "You owe " + book.name(pair.to)
                        pair.to -> book.name(pair.from) + " owes you"
                        else -> book.pairLabel(pair)
                    }
                    if (group.archived) Line(label, money(pair.cents))
                    else Surface({ settle(pair) }, color = androidx.compose.ui.graphics.Color.Transparent) {
                        Row(Modifier.fillMaxWidth().heightIn(min = GastaSize.touch),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PersonInitial(book.name(who))
                            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            Text(money(pair.cents), Modifier.widthIn(max = 134.dp), style = MaterialTheme.typography.titleSmall,
                                color = when (book.owner) {
                                    pair.from -> LocalGastaColors.current.debit
                                    pair.to -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.onSurface
                                })
                            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(GastaSize.inlineIcon),
                                tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if (suggestions.isEmpty()) item { Text("Everyone is settled.") }
                item {
                    HorizontalDivider(color = LocalGastaColors.current.hairline)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { Section("Activity") }
                        if (!group.archived && book.owner != null) TextButton({ sheet = GroupSheet.Link }, enabled = !busy) { Text("Link existing") }
                    }
                }
                val events = rows
                if (events == null) item { if (!snapshot.failed) LoadingStatus("Reading group activity") }
                else if (events.isEmpty()) item {
                    StatusMessage(group.icon.art, "No group activity", "Each expense can have a different set of participants.")
                }
                else groupActivity(book, events, home.today, ::inspect)
            } else {
                item { TextButton({ tab = 0 }) { Text("Back to activity") } }
                item { Section("Who pays whom") }
                if (suggestions.isEmpty()) item { Text("Everyone is settled.") }
                items(suggestions) { pair ->
                    if (group.archived) Line(book.pairLabel(pair), money(pair.cents))
                    else Choice(book.pairLabel(pair), money(pair.cents)) { settle(pair) }
                }
                item { Section("Members") }
                items(book.members, key = { it.id }) { member ->
                    MemberRow(member, shares.getValue(member.id), net.getValue(member.id)) {
                        target = member.id
                        sheet = GroupSheet.Member
                    }
                }
            }
        }
        if (!group.archived) Box(Modifier.padding(bottom = 12.dp)) {
            Primary("+ Add expense", !busy) { sheet = GroupSheet.Expense }
        } else Primary("Restore group", !busy) { model.changeGroup(home, id, group.copy(archived = false), back) }
    }
    when (sheet) {
        GroupSheet.Link -> LinkPicker(home, model, close) {
            target = it.entry.id
            sheet = GroupSheet.Review
        }
        GroupSheet.Review -> {
            var source by remember(target) { mutableStateOf<Entry?>(null) }
            LedgerRead(target) { source = requireNotNull(model.store.detail(target)).entry }
            source?.let { ExpenseEditor(id, book, null, home, model, busy, { sheet = GroupSheet.Link }, ::finish, it) }
        }
        GroupSheet.Options -> Panel("Group options", close) {
            Choice("Members and balances") { tab = 1; close() }
            Choice("Group summary") { sheet = GroupSheet.Summary }
            Choice("Edit group") { sheet = GroupSheet.Edit }
            Choice(if (group.archived) "Restore group" else "Archive group") {
                model.changeGroup(home, id, group.copy(archived = !group.archived), back)
            }
        }
        GroupSheet.Edit -> GroupEditor(id, home, model, busy, close) { close() }
        GroupSheet.Expense -> ExpenseEditor(id, book, null, home, model, busy, close, ::finish)
        GroupSheet.Summary, GroupSheet.Member -> MemberSummary(book,
            if (sheet == GroupSheet.Member) target else null, close,
            { tab = 1; close() }, { settle(it) })
        GroupSheet.Settle -> {
            val pair = suggestions.find { it.from == payer && it.to == receiver }
            if (pair == null) Panel("Settle up", close) {
                if (suggestions.isEmpty()) Text("Everyone is settled.")
                suggestions.forEach { Choice(book.pairLabel(it), money(it.cents)) { settle(it) } }
            } else SettlePanel(id, book, pair, home, model, busy, close) { finish() }
        }
        GroupSheet.Inspect -> {
            val row = rows?.find { it.entry.id == target }
            if (row != null) ExpenseDetails(row, book, home, model, busy, close, ::finish)
            else Panel("Group activity", close) { Text(if (rows == null) "Loading…" else "Entry no longer available.") }
        }
        GroupSheet.Settlement -> ReceiptPanel(model, home, target, busy, close)
        null -> Unit
    }
}

internal fun GroupBook.pairLabel(pair: Suggestion) = name(pair.from) + " → " + name(pair.to)

@Composable
internal fun Section(text: String) {
    Text(text, Modifier.padding(vertical = 16.dp), style = MaterialTheme.typography.titleMedium)
}
