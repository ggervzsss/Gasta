package com.ggervzsss.gasta.app.loans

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
import java.time.LocalDate

@Composable
fun LoansScreen(home: Dashboard, model: GastaModel, busy: Boolean, back: () -> Unit, details: (String) -> Unit, initialLoan: String? = null) {
    var selected by rememberSaveable { mutableStateOf(initialLoan) }
    var component by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var settled by rememberSaveable { mutableStateOf(false) }
    var kind by rememberSaveable { mutableStateOf(home.position.debts[initialLoan]?.direction ?: Direction.IOwe) }
    var search by rememberSaveable { mutableStateOf("") }
    var settledSearch by rememberSaveable { mutableStateOf("") }
    var byDate by rememberSaveable { mutableStateOf(true) }
    val list = rememberLazyListState()
    val past = rememberLazyListState()
    val snapshot = rememberLoans(model, home, back)
    val today = bankDate(model.clock.millis())
    val exit = {
        when {
            component != null -> component = null
            selected != null -> selected = null
            settled -> settled = false
            else -> back()
        }
    }
    if (snapshot == null) {
        Page("Loans", exit) { LoadingRows("Reading loan activity") }
        return
    }
    val history = snapshot.history
    val refreshing = !snapshot.current(home)
    // A refresh can remove either the current loan or its group. Clear
    // invalid keys so the next Back never lands on a missing detail.
    LaunchedEffect(snapshot) {
        if (selected !in history) selected = null
        if (selected == null || component !in history ||
            history[component]?.debt?.bundle != history[selected]?.debt?.bundle) component = null
    }
    val path = recordPath(settled, selected?.takeIf { it in history }, component?.takeIf { it in history })
    NestedPages(path, exit) { entry ->
        if (entry is RecordPage.Detail) {
            val loan = history[entry.id] ?: return@NestedPages
            val scope = if (!entry.component && loan.debt.bundle != null)
                history.values.filter { it.debt.bundle == loan.debt.bundle } else listOf(loan)
            LoanDetail(scope, history.values, snapshot.home, model, busy || refreshing, today, exit, details, { component = it },
                { selected = it; component = null })
            return@NestedPages
        }
        val isSettled = entry == RecordPage.Archive
        val query = if (isSettled) settledSearch else search
        val names = snapshot.home.position.loanGroupNames
        val groups = remember(history) { history.values.groupBy { it.debt.bundle ?: it.id }.values }
        val shown = remember(groups, kind, query, isSettled, byDate, names) {
            val term = query.trim()
            groups.filter { group ->
                (isSettled || group.first().debt.direction == kind) && isSettled == group.all { it.debt.due == 0L } &&
                    (term.isEmpty() || group.any { "${it.debt.person} ${it.description} ${names[it.debt.bundle].orEmpty()}".contains(term, true) })
            }.let { matches ->
                if (isSettled) matches.sortedByDescending { group ->
                    group.maxOf { it.activity.lastOrNull()?.entry?.at ?: it.origin.entry.at }
                }
                else if (byDate) matches.sortedBy { it.nextDate() ?: LocalDate.MAX }
                else matches.sortedBy { it.first().debt.person.lowercase() }
            }
        }
        val totals = remember(history) {
            listOf(Direction.IOwe, Direction.OwedToMe).map { d -> history.values.filter { it.debt.direction == d }.map { it.debt.due }.total() }
        }
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = GastaSize.gutter)) {
            Top(if (isSettled) "Settled loans" else "Loans", exit) {
                if (!isSettled) IconButton({ creating = true }, Modifier.guide(Tour.Debt)) { Icon(painterResource(R.drawable.ic_plus), "New loan") }
            }
            LazyColumn(state = if (isSettled) past else list, contentPadding = PaddingValues(bottom = 24.dp)) {
                item {
                    if (!isSettled) UnderlinedTabs(listOf("I owe", "Owed to me"), if (kind == Direction.IOwe) 0 else 1, totals) {
                        kind = if (it == 0) Direction.IOwe else Direction.OwedToMe
                    }
                    Spacer(Modifier.height(14.dp))
                    SearchField(query, "Search people or loans") { if (isSettled) settledSearch = it else search = it }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(if (isSettled) "History" else "Open loans", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        if (!isSettled) TextButton({ byDate = !byDate }) { Text(if (byDate) "↓ Due date" else "↓ Name") }
                    }
                    if (shown.isEmpty()) StatusMessage(R.drawable.art_menu_loans,
                        if (query.isNotBlank()) "No matching loans" else if (isSettled) "No settled loans" else "No open loans",
                        if (query.isNotBlank()) "Try a different name or purpose." else if (isSettled) "Fully paid loans will appear here."
                        else "Track money you borrow or lend and schedule each repayment.") {
                        if (!isSettled && query.isBlank()) Primary("Record a loan") { creating = true }
                    }
                }
                items(shown, key = { it.first().id }) { group ->
                    LoanRow(group, names[group.first().debt.bundle], today, isSettled) { selected = group.first().id }
                    HorizontalDivider(color = LocalGastaColors.current.hairline)
                }
                if (!isSettled) item {
                    ArchiveLink("Settled loans") { settled = true }
                }
            }
        }
    }
    if (creating) LoanForm(snapshot.home, model, busy || refreshing, kind, { creating = false }) { id, direction ->
        creating = false
        kind = direction
        selected = id
    }
}

private fun List<LoanHistory>.nextDate() = mapNotNull { it.next?.due?.date }.minOrNull()

@Composable
private fun LoanRow(group: List<LoanHistory>, name: String?, today: LocalDate, settled: Boolean, select: () -> Unit) {
    val first = group.first()
    val date = group.nextDate()
    val purpose = group.groupCaption(name)
    val amount = group.map { if (settled) it.debt.principal else it.debt.due }.total()
    val caption = if (settled) {
        (if (first.debt.direction == Direction.IOwe) "Borrowed" else "Lent") + " · " + purpose
    } else purpose
    val timing = when {
        settled -> group.mapNotNull { it.activity.lastOrNull()?.entry?.at }.maxOrNull()?.let { bankDate(it).format(shortDate) }.orEmpty()
        date == null -> "No due date"
        else -> date.dueLabel(today)
    }
    Surface(select, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.heightIn(min = 70.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Illustration(if (group.size > 1) R.drawable.art_menu_groups else first.art)
            Column(Modifier.weight(1f)) {
                Text(first.debt.person, style = MaterialTheme.typography.titleSmall)
                val types = group.map { it.subtitle }.distinct()
                val label = types.singleOrNull() ?: "Mixed types"
                Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Column(Modifier.widthIn(max = 136.dp), horizontalAlignment = Alignment.End) {
                Text(money(amount), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
                Text(timing, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End,
                    color = if (!settled && date != null && date < today) LocalGastaColors.current.debit else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
