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
fun ReportScreen(home: Dashboard, model: GastaModel, back: () -> Unit, details: (String) -> Unit) {
    var selection by rememberSaveable(stateSaver = selectionSaver) { mutableStateOf<Selection?>(null) }
    val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val chosen = selection
    if (chosen != null) {
        BackHandler { selection = null }
        ContributingEntries(model,home,chosen,{ selection = null },details)
    } else holder.SaveableStateProvider("summary") {
        ReportSummary(home,model,back) { selection = it }
    }
}

@Composable
private fun ReportSummary(home: Dashboard, model: GastaModel, back: () -> Unit, open: (Selection) -> Unit) {
    val today = LocalDate.parse(home.today)
    var day by rememberSaveable { mutableStateOf(home.today) }
    var unit by rememberSaveable { mutableStateOf("Month") }
    var basis by rememberSaveable { mutableStateOf(AverageBasis.Tracked) }
    var net by rememberSaveable { mutableStateOf(false) }
    val date = LocalDate.parse(day)
    val start = when (unit) { "Month" -> date.withDayOfMonth(1); "Year" -> date.withDayOfYear(1); else -> date }
    fun move(n: Long) = when (unit) { "Month" -> start.plusMonths(n); "Year" -> start.plusYears(n); else -> start.plusDays(n) }
    val period = Period(start.toString(), move(1).minusDays(1).toString())
    var report by remember(period, home.cursor.revision) { mutableStateOf<Report?>(null) }
    LedgerRead(period, home.cursor.revision) { report = model.store.report(period) }
    Page("Reports", back) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("Day", "Month", "Year").forEach { label -> FilterChip(unit == label, { unit = label }, { Text(label) }) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ day = move(-1).toString() }) { Text("Earlier") }
            Text(when (unit) { "Month" -> start.format(DateTimeFormatter.ofPattern("MMM uuuu")); "Year" -> start.year.toString(); else -> day })
            TextButton({ day = move(1).toString() }, enabled = move(1) <= today) { Text("Later") }
        }
        val r = report ?: run { LinearProgressIndicator(Modifier.fillMaxWidth()); return@Page }
        Text("Personal spending", style = MaterialTheme.typography.titleMedium)
        Text(money(r.spending), style = MaterialTheme.typography.headlineLarge)
        TextButton({ open(Selection("Personal spending", period, spending = true)) }) { Text("View spending entries") }
        if (r.refund > 0L) Choice("My refunds", money(r.refund)) { open(Selection("Refunds", period, refunds = true)) }
        else Line("My refunds", money(0))
        Line("Net spending", money(r.net))
        if (unit != "Day") {
            r.highestDay?.let { high ->
                Choice("Highest tracked day · $high", money(r.daily.getValue(high).spending)) {
                    open(Selection("Highest day", Period(high.toString(), high.toString())))
                }
            }
            r.lowestDay?.let { low ->
                Choice("Lowest tracked day · $low", money(r.daily.getValue(low).spending)) {
                    open(Selection("Lowest day", Period(low.toString(), low.toString())))
                }
            }
        }
        Text("Daily average", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            AverageBasis.entries.forEach { b -> FilterChip(basis == b, { basis = b }, { Text(b.name) }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(net, { net = it })
            Text(" Use net spending")
        }
        Line("${if (net) "Net" else "Gross"} · ${r.dayCount(basis)} ${if (r.dayCount(basis) == 1L) "day" else "days"}", r.average(basis, net)?.let(::money) ?: "—")
        Text(when (basis) {
            AverageBasis.Tracked -> "Days with a budget or personal spending"
            AverageBasis.Calendar -> "Every calendar day in the selected period"
            AverageBasis.Spending -> "Only days with gross personal spending"
        }, style = MaterialTheme.typography.bodySmall)
        if (unit != "Day" && r.daily.isNotEmpty()) {
            SpendingTrend(r,unit == "Year") { label, dates ->
                open(Selection(label,dates,spending = true))
            }
        }
        Text("Categories", style = MaterialTheme.typography.titleMedium)
        r.categories.forEach { (key, amount) ->
            val title = when (key) {
                is SpendingCategory.Custom -> home.position.catalog.category(key.id)?.name ?: "Previous category"
                SpendingCategory.Interest -> "Interest"
                SpendingCategory.Gifts -> "Gifts"
                SpendingCategory.General -> "General"
            }
            Choice(title, money(amount)) { open(Selection(title, period, category = key)) }
        }
        HorizontalDivider()
        Text("Cash flow", style = MaterialTheme.typography.titleMedium)
        Choice("All movements", "Separate from personal spending") { open(Selection("Movements", period, movement = true)) }
        Line("Income", money(r.income))
        Line("Money in", money(r.inflow))
        Line("Money out", money(r.outflow))
        Line("Internal transfers", money(r.transfer))
        Line("Principal paid", money(r.principalPaid))
        Line("Principal received", money(r.principalReceived))
        Text("Principal includes record-only and linked repayments. Money in and out count actual movements once.", style = MaterialTheme.typography.bodySmall)
        Line("Losses", money(r.loss))
        Text("Current balances · today", style = MaterialTheme.typography.titleMedium)
        Line("Total holdings", money(home.position.holdings))
        val debts = home.position.debts.values
        Line("I owe", money(debts.filter { it.direction == Direction.IOwe }.map { it.due }.total()))
        Line("Owed to me", money(debts.filter { it.direction == Direction.OwedToMe }.map { it.due }.total()))
        Text("Sources · selected period", style = MaterialTheme.typography.titleMedium)
        r.sources.forEach { (id, s) ->
            val label = home.position.label(id)
            Choice(label, "View movements") { open(Selection(label, period.copy(account = id))) }
            if (s.opening > 0) Line("Opening", money(s.opening))
            Line("Purchases paid", money(s.purchasePayments))
            Line("Transfers in", money(s.transferredIn))
            Line("Transfers out", money(s.transferredOut))
            Line("In", money(s.inflow))
            Line("Out", money(s.outflow))
        }
    }
}

private val selectionSaver = androidx.compose.runtime.saveable.listSaver<Selection?, String>(
    save = { chosen ->
        if (chosen == null) emptyList() else with(chosen) {
            val kind = when (category) {
                is SpendingCategory.Custom -> "category"
                SpendingCategory.Gifts -> "gifts"
                SpendingCategory.General -> "general"
                SpendingCategory.Interest -> "interest"
                null -> ""
            }
            listOf(title, period.from, period.through, period.account.orEmpty(), kind,
                (category as? SpendingCategory.Custom)?.id.orEmpty(), spending.toString(), refunds.toString(), movement.toString())
        }
    },
    restore = { state ->
        val category = when (state[4]) {
            "category" -> SpendingCategory.Custom(state[5])
            "gifts" -> SpendingCategory.Gifts
            "general" -> SpendingCategory.General
            "interest" -> SpendingCategory.Interest
            else -> null
        }
        Selection(state[0],Period(state[1],state[2],state[3].ifEmpty { null }),category,
            state[6].toBoolean(),state[7].toBoolean(),state[8].toBoolean())
    },
)

private data class Selection(
    val title: String, val period: Period, val category: SpendingCategory? = null,
    val spending: Boolean = false, val refunds: Boolean = false, val movement: Boolean = false,
) {
    fun accepts(row: Posted) = when {
        category != null -> row.spendingCategory() == category
        spending -> row.effect.spending > 0
        refunds -> row.effect.refund > 0
        movement -> row.effect.changes.isNotEmpty()
        else -> true
    }
}

@Composable
private fun ContributingEntries(model: GastaModel, home: Dashboard, filter: Selection, back: () -> Unit, details: (String) -> Unit) {
    var rows by remember(home.cursor.revision) { mutableStateOf<List<Posted>>(emptyList()) }
    var more by remember(home.cursor.revision) { mutableStateOf(false) }
    var offset by remember(home.cursor.revision) { mutableIntStateOf(0) }
    var request by remember(home.cursor.revision) { mutableIntStateOf(0) }
    LedgerRead(home.cursor.revision, request) {
        val matches = mutableListOf<Posted>()
        var index = request
        var page: List<Posted>
        do {
            page = model.store.read(filter.period, 100, index)
            matches += page.filter(filter::accepts)
            index += page.size
        } while (page.size == 100 && matches.size < 50)
        rows = rows + matches
        offset = index
        more = page.size == 100
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp)) {
        Top(filter.title, back)
        Text(filter.period.from + " – " + filter.period.through)
        LazyColumn {
            items(rows, key = { it.entry.id }) { row ->
                ActivityRow(row, home.position, false, account = filter.period.account) { details(row.entry.id) }
                if (filter.spending || filter.category != null) Line("Personal share", money(row.effect.spending))
                if (filter.refunds) Line("My refund", money(row.effect.refund))
            }
            if (more) item { TextButton({ request = offset; more = false }) { Text("Earlier entries") } }
        }
    }
    BackHandler(onBack = back)
}
