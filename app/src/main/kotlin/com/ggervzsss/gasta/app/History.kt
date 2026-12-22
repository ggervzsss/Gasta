package com.ggervzsss.gasta.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.ggervzsss.gasta.app.home.ActivityRow
import com.ggervzsss.gasta.app.home.title
import com.ggervzsss.gasta.app.presets.CategoryPicker
import java.time.LocalDate
import java.time.YearMonth
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
fun HistoryScreen(home: Dashboard, model: GastaModel, masked: Boolean, back: () -> Unit, details: (String) -> Unit, initialDay: String?, onEntry: (String) -> Unit) {
    var from by rememberSaveable { mutableStateOf(initialDay.orEmpty()) }
    var through by rememberSaveable { mutableStateOf(initialDay ?: home.today) }
    var account by rememberSaveable { mutableStateOf<String?>(null) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var filters by rememberSaveable { mutableStateOf(false) }
    var rows by remember(from,through,account,category,home.cursor.revision) { mutableStateOf<List<Posted>>(emptyList()) }
    var count by rememberSaveable { mutableIntStateOf(60) }
    var more by remember(from,through,account,category,home.cursor.revision) { mutableStateOf(false) }
    var corrections by rememberSaveable { mutableStateOf(false) }
    if (corrections && !masked) {
        CorrectionsScreen(home, model) { corrections = false }
        return
    }
    var opening by rememberSaveable { mutableStateOf(false) }
    var hasOpening by remember(from,through,home.cursor.revision) { mutableStateOf<Boolean?>(null) }
    LedgerRead(from,through,home.cursor.revision) {
        if (from == through && from < home.today && !masked) {
            hasOpening = model.store.report(Period(from,through)).daily[LocalDate.parse(from)]?.budgetSet == true
        }
    }
    val period = Period(from.ifBlank { "0001-01-01" }, through, account)
    LedgerRead(home.cursor.revision, period, count, category) {
        val results = mutableListOf<Posted>()
        var offset = 0
        do {
            val page = model.store.read(period, 100, offset)
            results += page.filter { category == null || (it.entry.action as? Purchase)?.category == category }
            offset += page.size
        } while (page.size == 100 && results.size <= count)
        rows = results.take(count)
        more = results.size > count
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp)) {
        Top("History", back) {
            TextButton({ calendar = true }) { Text("Calendar") }
            TextButton({ filters = true }) { Text("Filters") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${from.ifBlank { "All dates" }}  –  $through", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
            if (!masked) TextButton({ corrections = true }) { Text("Changes") }
        }
        val filterLabels = listOfNotNull(account?.let { home.position.label(it) }, home.position.catalog.category(category)?.name)
        if (filterLabels.isNotEmpty()) {
            Text(filterLabels.joinToString(" · "), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary)
        }
        if (from == through && !masked) {
            Row {
                TextButton({ onEntry(from) }) { Text("Add expense") }
                if (hasOpening == false) TextButton({ opening = true }) { Text("Record missed budget") }
            }
        }
        LazyColumn {
            if (rows.isEmpty()) item { Text("No activity in this selection.", Modifier.padding(vertical = 22.dp)) }
            rows.groupBy { it.entry.day }.forEach { (day, entries) ->
                item(key = "day$day") { Text(day, Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.titleMedium) }
                items(entries, key = { it.entry.id }) { row -> ActivityRow(row, home.position, masked, account = account) { details(row.entry.id) } }
            }
            if (more) item { TextButton({ count += 60 }) { Text("Show earlier entries") } }
        }
    }
    if (opening && !masked) PastBudgetPanel(home,model,from) { opening = false }
    if (calendar) ActivityCalendar(model,home,through,{ calendar = false }) { day ->
        from = day
        through = day
        count = 60
        calendar = false
    }
    if (filters) HistoryFilters(home,from,through,account,category,{ filters = false }) { start,end,source,group ->
        from = start
        through = end
        account = source
        category = group
        count = 60
        filters = false
    }
}

@Composable
private fun HistoryFilters(
    home: Dashboard, start: String, end: String, source: String?, group: String?, dismiss: () -> Unit,
    apply: (String, String, String?, String?) -> Unit,
) {
    var from by rememberSaveable { mutableStateOf(start) }
    var through by rememberSaveable { mutableStateOf(end) }
    var account by rememberSaveable { mutableStateOf(source) }
    var category by rememberSaveable { mutableStateOf(group) }
    var categories by rememberSaveable { mutableStateOf(false) }
    Panel("Filter activity",dismiss) {
        Input("From · YYYY-MM-DD", from, { from = it })
        Input("Through · YYYY-MM-DD", through, { through = it })
        Choice("Today") { from = home.today; through = home.today }
        Choice("All dates") { from = ""; through = home.today }
        if (category != null) TextButton({ category = null }) { Text("Clear category filter") }
        Choice("Category", home.position.catalog.category(category)?.name ?: "All") { categories = true }
        Choice("All balances", selected = account == null) { account = null }
        Choice("Daily cash", selected = account == CASH) { account = CASH }
        home.position.accounts.forEach { (id, a) -> Choice(a.name, selected = account == id) { account = id } }
        val valid = runCatching {
            val start = if (from.isBlank()) LocalDate.MIN else LocalDate.parse(from)
            start <= LocalDate.parse(through) && through <= home.today
        }.getOrDefault(false)
        if (!valid) Text("Enter a valid date range ending today or earlier.")
        Primary("Show activity", valid) { apply(from,through,account,category) }
    }
    if (categories) CategoryPicker(home.position.catalog, emptyList(), category, { category = it; categories = false }, { categories = false })
}

@Composable
fun SettingsScreen(style: Appearance, model: GastaModel, back: () -> Unit, presets: () -> Unit, recovery: () -> Unit, reminders: () -> Unit) {
    Page("Settings", back) {
        Text("Appearance", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("System","Light","Dark").forEach { mode ->
                FilterChip(style.mode == mode, { model.preferences(style.copy(mode = mode)) }, { Text(mode) })
            }
        }
        var schedule by rememberSaveable { mutableStateOf(false) }
        Choice("Scheduled dark mode", style.darkStart + " – " + style.darkEnd, style.mode == "Schedule") { schedule = true }
        if (schedule) Panel("Dark mode schedule", { schedule = false }) {
            var from by rememberSaveable { mutableStateOf(style.darkStart) }
            var until by rememberSaveable { mutableStateOf(style.darkEnd) }
            Text("Use local time in 24-hour format.")
            Input("Dark from",from,{ from = it })
            Input("Light from",until,{ until = it })
            val valid = from != until && listOf(from,until).all { it.length == 5 && runCatching { java.time.LocalTime.parse(it) }.isSuccess }
            Primary("Apply schedule",valid) {
                model.preferences(style.copy(mode = "Schedule", darkStart = from, darkEnd = until))
                schedule = false
            }
        }
        Choice("Plus Jakarta Sans", selected = !style.systemFont) { model.preferences(style.copy(systemFont = false)) }
        Choice("System font", selected = style.systemFont) { model.preferences(style.copy(systemFont = true)) }
        Choice("Haptic feedback", "After a successful save", style.haptic) { model.preferences(style.copy(haptic = !style.haptic)) }
        Choice("Hide amounts", selected = style.masked) { model.preferences(style.copy(masked = !style.masked)) }
        Choice("Reminders", "Bills, loans, check-ins and insights", onClick = reminders)
        Choice("Presets and categories", onClick = presets)
        Choice("Backup & recovery", "Encrypted, portable copies", onClick = recovery)
    }
}
