package com.ggervzsss.gasta.app.history

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.*
import com.ggervzsss.gasta.app.budget.PastBudgetPanel
import com.ggervzsss.gasta.app.budget.SetupPanel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import kotlinx.coroutines.delay

private enum class HistoryPage { Day, Search }
private enum class HistorySheet { Calendar, Filters, Add, Summary, Missed, Adjustment }

private data class HistoryDay(
    val date: String, val revision: Long, val sunday: LocalDate, val marks: Set<LocalDate>, val rows: List<Posted>,
)

@Composable
internal fun HistoryScreen(
    home: Dashboard, model: GastaModel, back: () -> Unit,
    details: (String) -> Unit, initialDay: String?, onEntry: (String) -> Unit, review: HistoryFilter? = null,
) {
    var requested by rememberSaveable { mutableStateOf(initialDay ?: home.today) }
    var page by rememberSaveable { mutableStateOf(if (review == null) HistoryPage.Day else HistoryPage.Search) }
    var sheet by rememberSaveable { mutableStateOf<HistorySheet?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable(stateSaver = historyFilterSaver) { mutableStateOf(HistoryFilter()) }
    var across by rememberSaveable(stateSaver = historyFilterSaver) { mutableStateOf(review ?: HistoryFilter()) }
    val dayState = rememberLazyListState()
    val searchState = rememberLazyListState()
    var limit by rememberSaveable { mutableIntStateOf(60) }
    val search = page == HistoryPage.Search
    val today = LocalDate.parse(home.today)
    var loaded by remember(home.cursor.generation) { mutableStateOf<HistoryDay?>(null) }
    val selected = loaded?.date ?: requested
    val changingDay = selected != requested
    val day = LocalDate.parse(selected)
    val close = { sheet = null }
    fun choose(date: LocalDate) {
        requested = date.toString()
        page = HistoryPage.Day
        dayState.requestScrollToItem(0)
        close()
    }
    val exit = { if (search && review == null) page = HistoryPage.Day else back() }
    val rev = home.cursor.revision
    // Publish the date, week markers and rows together. Reuse the markers within
    // a week, and never put an old day's balances under a different date.
    LedgerRead(requested, rev, home.cursor.generation, onDismiss = { requested = selected }) {
        val target = requested
        val sunday = LocalDate.parse(target).sunday()
        val marks = loaded?.takeIf { it.sunday == sunday && it.revision == rev }?.marks
            ?: model.store.activityDays(sunday, sunday.plusDays(6))
        val rows = model.store.all(Period(target, target))
        if (target == requested) loaded = HistoryDay(target, rev, sunday, marks, rows)
    }
    val entries = loaded?.rows
    val summary = remember(entries, selected) { entries?.let { historyMoney(selected, it) } }
    val visible = remember(entries, filter) {
        entries.orEmpty().filter { filter.matches(it, home.position, "") }
    }
    val canStart = summary != null && summary.cash.opening == null && day <= today
    val openingLabel = if (day == today) "Start budget" else "Record missed budget"
    // Ignore actions on the outgoing date without flashing disabled button colors.
    val dateAction = if (changingDay) Modifier.semantics { disabled() } else Modifier
    val add = { if (!changingDay) sheet = HistorySheet.Add }
    val path = if (search && review == null) listOf(HistoryPage.Day, HistoryPage.Search) else listOf(page)
    NestedPages(path, exit) { screen ->
        val searching = screen == HistoryPage.Search
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = GastaSize.gutter)) {
            Top(if (searching) "Search history" else "History", exit) {
                if (!searching) {
                    IconButton({ requested = selected; page = HistoryPage.Search }) {
                        Icon(painterResource(R.drawable.ic_search), "Search all dates")
                    }
                    IconButton({ requested = selected; sheet = HistorySheet.Calendar }, Modifier.guide(Tour.Activity)) {
                        Icon(painterResource(R.drawable.ic_calendar), "Choose a day")
                    }
                    IconButton(add, dateAction) { Icon(painterResource(R.drawable.ic_plus), "Add entry") }
                }
            }
            if (searching) {
                HistorySearch(home, model, across, query, limit, searchState,
                    update = { query = it; limit = 60; searchState.requestScrollToItem(0) },
                    filter = { sheet = HistorySheet.Filters }, next = { limit += 60 }, select = ::choose, details = details)
            } else {
                LazyColumn(Modifier.fillMaxWidth(), dayState, contentPadding = PaddingValues(bottom = GastaSize.gutter)) {
                    item {
                        Box {
                            Column {
                                Week(day, today, loaded?.marks.orEmpty(), LocalDate.parse(requested),
                                    { requested = selected; sheet = HistorySheet.Calendar }, ::choose)
                            }
                            if (changingDay) PendingRead()
                        }
                        if (summary != null && !entries.isNullOrEmpty()) {
                            DayTotals(summary) { if (!changingDay) sheet = HistorySheet.Summary }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(day.caption(today), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            TextButton({ if (!changingDay) sheet = HistorySheet.Filters }, dateAction) { Text("Filters") }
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
                                    canStart && day < today -> "You can still record a missed expense or budget."
                                    else -> "Add an expense to begin tracking this day."
                                }) {
                                if (empty) Primary("Add entry", click = add)
                            }
                        }
                    }
                    items(visible, key = { it.entry.id }) { row ->
                        ActivityRow(row, home.position, filter.account) { if (!changingDay) details(row.entry.id) }
                        HorizontalDivider(color = LocalGastaColors.current.hairline)
                    }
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
        HistorySheet.Add -> Panel("Add entry", close) {
            Text(day.caption(today))
            Choice("Add expense", "Record a purchase from this day") { close(); onEntry(selected) }
            if (canStart) Choice(openingLabel, "Set this day’s opening amount") { sheet = HistorySheet.Missed }
            if (summary?.cash?.opening != null) Choice("Adjust budget") { sheet = HistorySheet.Adjustment }
        }
        HistorySheet.Summary -> if (summary != null) HistoryDaySummary(day.caption(today), summary, openingLabel, close) {
            sheet = if (summary.cash.opening == null) HistorySheet.Missed else HistorySheet.Adjustment
        }
        HistorySheet.Missed -> {
            if (day == today) SetupPanel(model, home, model.busy.collectAsStateWithLifecycle().value, close)
            else PastBudgetPanel(home, model, selected, close)
        }
        HistorySheet.Adjustment -> HistoryAdjustment(home, model, selected, close)
        null -> Unit
    }
}

@Composable
private fun HistorySearch(
    home: Dashboard, model: GastaModel, selection: HistoryFilter, query: String, limit: Int,
    state: LazyListState, update: (String) -> Unit, filter: () -> Unit, next: () -> Unit,
    select: (LocalDate) -> Unit, details: (String) -> Unit,
) {
    var result by remember(selection, query, home.cursor.generation) { mutableStateOf(SearchPage()) }
    var loadedRevision by remember { mutableLongStateOf(-1L) }
    var loading by remember(selection, query, limit, home.cursor.revision) { mutableStateOf(true) }
    LedgerRead(home.cursor.revision, query, selection, limit) {
        if (query.isNotEmpty() && result.rows.isEmpty()) delay(175)
        val previous = if (loadedRevision == home.cursor.revision) result else SearchPage()
        val position = home.position
        result = model.store.activityPage(selection.period(home.today), previous, limit) { row ->
            selection.matches(row, position, query)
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
                ActivityRow(item, home.position, selection.account) { details(item.entry.id) }
                HorizontalDivider(color = LocalGastaColors.current.hairline)
            }
        }
        if (loading) item { LoadingStatus("Searching activity") }
        else if (result.more) item { TextButton(next) { Text("Show earlier entries") } }
    }
}
