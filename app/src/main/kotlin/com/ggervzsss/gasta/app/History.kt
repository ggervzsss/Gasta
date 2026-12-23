package com.ggervzsss.gasta.app

import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.app.budget.SetupPanel
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.history.*
import com.ggervzsss.gasta.app.home.ActivityRow
import com.ggervzsss.gasta.app.presets.SearchField
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.delay
import java.time.LocalDate

private enum class HistoryPage { Day, Search, Changes }
private enum class HistorySheet { Calendar, Filters, Options, Add, Summary, Missed, Adjustment }

@Composable
internal fun HistoryScreen(
    home: Dashboard, model: GastaModel, masked: Boolean, back: () -> Unit,
    details: (String) -> Unit, initialDay: String?, onEntry: (String) -> Unit, review: HistoryFilter? = null,
) {
    var selected by rememberSaveable { mutableStateOf(initialDay ?: home.today) }
    var page by rememberSaveable { mutableStateOf(if (review == null) HistoryPage.Day else HistoryPage.Search) }
    var sheet by rememberSaveable { mutableStateOf<HistorySheet?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable(stateSaver = historyFilterSaver) { mutableStateOf(HistoryFilter()) }
    var across by rememberSaveable(stateSaver = historyFilterSaver) { mutableStateOf(review ?: HistoryFilter()) }
    var origin by rememberSaveable { mutableStateOf(HistoryPage.Day) }
    val dayState = rememberLazyListState()
    val searchState = rememberLazyListState()
    var limit by rememberSaveable { mutableIntStateOf(60) }
    val search = page == HistoryPage.Search
    val today = LocalDate.parse(home.today)
    val day = LocalDate.parse(selected)
    val close = { sheet = null }
    fun choose(date: LocalDate) {
        selected = date.toString()
        page = HistoryPage.Day
        dayState.requestScrollToItem(0)
        close()
    }
    fun changes() {
        origin = page
        page = HistoryPage.Changes
        close()
    }
    if (page == HistoryPage.Changes && !masked) {
        CorrectionsScreen(home, model) { page = origin }
        return
    }
    val exit = { if (search && review == null) page = HistoryPage.Day else back() }
    BackHandler(enabled = search && sheet == null, onBack = exit)
    val rev = home.cursor.revision
    val sunday = day.sunday()
    var week by remember(sunday, rev) { mutableStateOf(emptySet<LocalDate>()) }
    var entries by remember(day, home.cursor.generation) { mutableStateOf<List<Posted>?>(null) }
    LedgerRead(sunday, rev) {
        week = model.store.report(Period(sunday.toString(), sunday.plusDays(6).toString())).daily.keys
    }
    LedgerRead(selected, rev) { entries = model.store.all(Period(selected, selected)) }
    val summary = remember(entries, selected) { entries?.let { historyMoney(selected, it) } }
    val visible = remember(entries, filter, masked) {
        entries.orEmpty().filter { filter.matches(it, home.position, "", masked) }
    }
    val canStart = summary != null && summary.cash.opening == null && day <= today
    val openingLabel = if (day == today) "Start budget" else "Record missed budget"
    val add = { sheet = HistorySheet.Add }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = GastaSize.gutter)) {
        Top(if (search) "Search history" else "History", exit) {
            if (search) {
                if (!masked) TextButton(::changes) { Text("Changes") }
            } else {
                IconButton({ page = HistoryPage.Search }) {
                    Icon(painterResource(R.drawable.ic_search), "Search all dates")
                }
                IconButton({ sheet = HistorySheet.Options }) {
                    Icon(painterResource(R.drawable.ic_more), "History options")
                }
                if (!masked) IconButton(add) { Icon(painterResource(R.drawable.ic_plus), "Add entry") }
            }
        }
        if (search) {
            HistorySearch(home, model, masked, across, query, limit, searchState,
                update = { query = it; limit = 60; searchState.requestScrollToItem(0) },
                filter = { sheet = HistorySheet.Filters }, next = { limit += 60 }, select = ::choose, details = details)
        } else {
            LazyColumn(Modifier.fillMaxWidth(), dayState, contentPadding = PaddingValues(bottom = GastaSize.gutter)) {
                item {
                    Week(day, today, week, { sheet = HistorySheet.Calendar }, ::choose)
                    if (summary != null && !entries.isNullOrEmpty()) {
                        DayTotals(summary, masked) { sheet = HistorySheet.Summary }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(day.caption(today), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TextButton({ sheet = HistorySheet.Filters }) { Text("Filters") }
                    }
                    if (filter != HistoryFilter()) Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(filter.summary(home.position) + " · Full day totals above", Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall)
                        TextButton({ filter = HistoryFilter() }) { Text("Clear") }
                    }
                    if (entries == null) LoadingStatus("Loading activity")
                    else if (visible.isEmpty()) {
                        val empty = entries.isNullOrEmpty()
                        StatusMessage(R.drawable.art_receipt, if (empty) "No entries this day" else "No matching entries",
                            when {
                                !empty -> "Try a different filter."
                                masked -> "Select a different day to view its activity."
                                canStart && day < today -> "You can still record a missed expense or budget."
                                else -> "Add an expense to begin tracking this day."
                            }) {
                            if (empty && !masked) Primary("Add entry", click = add)
                        }
                    }
                }
                items(visible, key = { it.entry.id }) { row ->
                    ActivityRow(row, home.position, masked, filter.account) { details(row.entry.id) }
                    HorizontalDivider(color = LocalGastaColors.current.hairline)
                }
            }
        }
    }
    when (sheet) {
        HistorySheet.Calendar -> ActivityCalendar(model, home, selected, close) { choose(LocalDate.parse(it)) }
        HistorySheet.Filters -> HistoryFilters(home, day.takeUnless { search }, if (search) across else filter, close) {
            if (search) { across = it; limit = 60; searchState.requestScrollToItem(0) }
            else { filter = it; dayState.requestScrollToItem(0) }
            close()
        }
        HistorySheet.Options -> Panel("History options", close) {
            Choice("Choose a day") { sheet = HistorySheet.Calendar }
            if (!masked) Choice("Changes", "Corrections and removed entries", onClick = ::changes)
        }
        HistorySheet.Add -> if (!masked) Panel("Add entry", close) {
            Text(day.caption(today))
            Choice("Add expense", "Record a purchase from this day") { close(); onEntry(selected) }
            if (canStart) Choice(openingLabel, "Set this day’s opening amount") { sheet = HistorySheet.Missed }
            if (summary?.cash?.opening != null) Choice("Adjust budget") { sheet = HistorySheet.Adjustment }
        }
        HistorySheet.Summary -> if (summary != null) HistoryDaySummary(day.caption(today), summary, masked, openingLabel, close) {
            sheet = if (summary.cash.opening == null) HistorySheet.Missed else HistorySheet.Adjustment
        }
        HistorySheet.Missed -> if (!masked) {
            if (day == today) SetupPanel(model, home, model.busy.collectAsStateWithLifecycle().value, close)
            else PastBudgetPanel(home, model, selected, close)
        }
        HistorySheet.Adjustment -> if (!masked) HistoryAdjustment(home, model, selected, close)
        null -> Unit
    }
}

@Composable
private fun HistorySearch(
    home: Dashboard, model: GastaModel, masked: Boolean, selection: HistoryFilter, query: String, limit: Int,
    state: LazyListState, update: (String) -> Unit, filter: () -> Unit, next: () -> Unit,
    select: (LocalDate) -> Unit, details: (String) -> Unit,
) {
    var result by remember(selection, query, masked, home.cursor.generation) { mutableStateOf(SearchPage()) }
    var loadedRevision by remember { mutableLongStateOf(-1L) }
    var loading by remember(selection, query, limit, masked, home.cursor.revision) { mutableStateOf(true) }
    LedgerRead(home.cursor.revision, query, selection, limit, masked) {
        if (query.isNotEmpty() && result.rows.isEmpty()) delay(175)
        val previous = if (loadedRevision == home.cursor.revision) result else SearchPage()
        val position = home.position
        result = model.store.activityPage(selection.period(home.today), previous, limit) { row ->
            selection.matches(row, position, query, masked)
        }
        loadedRevision = home.cursor.revision
        loading = false
    }
    val matches = result.rows
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { SearchField(query, "Search history", update) }
        TextButton(filter) { Text("Filters") }
    }
    val range = if (selection.from.isBlank() && selection.through.isBlank()) "All dates"
        else selection.from.ifBlank { "Start" } + " – " + selection.through.ifBlank { "Today" }
    val count = when {
        loading -> ""
        result.more -> "${matches.size}+ entries"
        matches.size == 1 -> "1 entry"
        else -> "${matches.size} entries"
    }
    Text(listOf(range, selection.summary(home.position), count).filter(String::isNotBlank).joinToString(" · "),
        Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall)
    LazyColumn(Modifier.fillMaxWidth(), state) {
        if (!loading && matches.isEmpty()) item { Text("No matching entries.") }
        matches.groupBy { it.entry.day }.forEach { (date, rows) ->
            val day = LocalDate.parse(date)
            item("heading-$date") { TextButton({ select(day) }) { Text(day.caption(LocalDate.parse(home.today))) } }
            items(rows, key = { it.entry.id }) { item ->
                ActivityRow(item, home.position, masked, selection.account) { details(item.entry.id) }
                HorizontalDivider(color = LocalGastaColors.current.hairline)
            }
        }
        if (loading) item { LoadingStatus("Searching activity") }
        else if (result.more) item { TextButton(next) { Text("Show earlier entries") } }
    }
}
