package com.ggervzsss.gasta.app.analytics

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.presets.catalogIcon
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate

internal val ShareKind.title get() = when (this) {
    ShareKind.Treat -> "Treats"
    ShareKind.TreatReceived -> "Treats for me"
    ShareKind.Lent -> "Lent"
    ShareKind.Contribution -> "Contributions"
}

private data class Breakdown(val id: String, val label: String, val amount: Long, val events: List<PeopleEvent>)

@Composable
internal fun PeopleAnalytics(
    home: Dashboard, store: LedgerStore, period: Period, periodLabel: String,
    person: String?, select: (String?) -> Unit, details: (String) -> Unit,
) {
    var data by remember(home.cursor.generation, period) { mutableStateOf<List<PeopleEvent>?>(null) }
    LedgerRead(period, home.cursor.revision, home.cursor.generation) { data = store.people(period) }
    val list = rememberLazyListState()
    val all = data
    if (all == null) {
        LoadingStatus("Finding shared expenses")
        return
    }
    val catalog = home.position.catalog
    val byPerson = person == null
    var sort by rememberSaveable { mutableStateOf<ShareKind?>(null) }
    val selectedKind = sort ?: if (all.none { it.kind == ShareKind.Treat } &&
        all.any { it.kind == ShareKind.TreatReceived }) ShareKind.TreatReceived else ShareKind.Treat
    key(person) {
        var categorySort by rememberSaveable { mutableStateOf(selectedKind) }
        val metric = if (byPerson) selectedKind else categorySort
        var choosing by rememberSaveable { mutableStateOf(false) }
        var activity by rememberSaveable { mutableStateOf<String?>(null) }
        var category by rememberSaveable { mutableStateOf<String?>(null) }
        val events = remember(all, person) { if (byPerson) all else all.filter { it.person == person } }
        val totals = remember(events) { PeopleTotals(events) }
        val rows = remember(events, metric, catalog.categories) {
            events.groupBy { if (byPerson) it.person else it.category.orEmpty() }.mapNotNull { (id, group) ->
                val selected = group.filter { it.kind == metric }
                if (!byPerson && selected.isEmpty()) return@mapNotNull null
                val label = if (byPerson) group.first().name else catalog.expenseLabel(id)
                Breakdown(id, label, selected.map { it.cents }.total(), selected)
            }.sortedWith(compareByDescending<Breakdown> { it.amount }.thenBy { it.label.lowercase() })
        }
        if (!byPerson) {
            BackHandler { select(null) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton({ select(null) }) {
                    Icon(painterResource(R.drawable.ic_back), null, Modifier.size(20.dp))
                    Text("People", Modifier.padding(start = 6.dp))
                }
                Spacer(Modifier.weight(1f))
                Text(periodLabel, style = MaterialTheme.typography.labelMedium)
            }
        }
        val scroll = if (byPerson) list else rememberLazyListState()
        LazyColumn(state = scroll, contentPadding = PaddingValues(bottom = 24.dp)) {
            if (!byPerson) item {
                Text(events.firstOrNull()?.name ?: person.orEmpty(), style = MaterialTheme.typography.headlineMedium)
                Text(if (totals.receipts == 1) "1 linked expense" else "${totals.receipts} linked expenses",
                    style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                Rule()
            }
            item {
                ShareSummary(totals, byPerson) { activity = it.name }
                if (events.isEmpty()) {
                    Text("No shared expenses in this period.", Modifier.padding(vertical = 16.dp))
                    Text("Choose Treat for me in Payment when someone covers your share. Use Paid for someone when you cover theirs.",
                        style = MaterialTheme.typography.bodyMedium)
                } else Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (byPerson) "By person" else "By category", Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium)
                    TextButton({ choosing = true }) {
                        Text(metric.title)
                        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp).rotate(90f))
                    }
                }
                if (events.isNotEmpty() && rows.isEmpty()) Text("No " + metric.title.lowercase() + " in this period.")
            }
            items(rows, key = { it.id }) { row ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!byPerson) Illustration(catalogIcon(catalog.category(row.id)?.icon), size = 30.dp)
                    Column(Modifier.weight(1f)) {
                        ReportRow(row.label, if (row.amount > 0) money(row.amount) else "—") {
                            if (byPerson) select(row.id) else category = row.id
                        }
                    }
                }
            }
            if (events.isNotEmpty()) item {
                Heading("Recent activity", "View all") { activity = "all" }
            }
            items(events.take(4)) { ShareActivity(it, catalog, byPerson, details) }
        }
        if (choosing) Panel(if (byPerson) "By person" else "By category", { choosing = false }) {
            ShareKind.entries.forEach { kind ->
                Choice(kind.title, selected = kind == metric) {
                    if (byPerson) sort = kind else categorySort = kind
                    choosing = false
                }
            }
        }
        val group = rows.find { it.id == category }
        if (activity != null || group != null) {
            val kind = ShareKind.entries.find { it.name == activity }
            val filtered = group?.events ?: if (kind == null) events else events.filter { it.kind == kind }
            val close = { category = null; activity = null }
            GastaSheet(group?.label ?: kind?.title ?: "All activity", close) {
                if (filtered.isEmpty()) Text("No matching expenses in this period.")
                else LazyColumn {
                    items(filtered) { event -> ShareActivity(event, catalog, byPerson) { close(); details(it) } }
                }
            }
        }
    }
}

private fun Catalog.expenseLabel(id: String?) =
    if (id.isNullOrEmpty()) "General" else category(id)?.name ?: "Previous category"

@Composable
private fun ShareActivity(event: PeopleEvent, catalog: Catalog, byPerson: Boolean, details: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { details(event.receipt) }.padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Illustration(catalogIcon(catalog.category(event.category)?.icon), size = 34.dp)
        Column(Modifier.weight(1f)) {
            Line(catalog.expenseLabel(event.category), money(event.cents))
            Row {
                val kind = if (event.kind == ShareKind.TreatReceived) "Treat for me" else event.kind.name
                Text(if (byPerson) event.name + " · " + kind else kind,
                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                Text(LocalDate.parse(event.day).format(shortDate), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    Rule()
}
