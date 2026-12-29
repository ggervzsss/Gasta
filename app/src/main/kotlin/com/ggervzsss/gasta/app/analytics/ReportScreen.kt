package com.ggervzsss.gasta.app.analytics

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.activity.PendingRead
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate

@Composable
fun ReportScreen(
    home: Dashboard, model: GastaModel, back: () -> Unit, fromReminder: Boolean = false, details: (String) -> Unit,
) {
    var selection by rememberSaveable(stateSaver = selectionSaver) { mutableStateOf<Selection?>(null) }
    val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val chosen = selection
    if (chosen != null) {
        BackHandler { selection = null }
        Contributions(model, home, chosen, { selection = null }, details)
    } else holder.SaveableStateProvider("summary") {
        ReportSummary(home, model, back, fromReminder, details) { selection = it }
    }
}

internal enum class ReportTab(val label: String) {
    Summary("Summary"), Spending("Spending"), Budget("Budget"), CashFlow("Cash flow"), People("People")
}

@Composable
private fun ReportSummary(
    home: Dashboard, model: GastaModel, back: () -> Unit, fromReminder: Boolean,
    details: (String) -> Unit, open: (Selection) -> Unit,
) {
    val today = LocalDate.parse(home.today)
    var day by rememberSaveable { mutableStateOf<String?>(null) }
    var unit by rememberSaveable { mutableStateOf(ReportUnit.Month) }
    // Only Year → Month → Day (or Week → Day) can be drilled into.
    var parents by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val up = {
        if (parents.isEmpty()) back() else {
            val previous = parents.last()
            parents = parents.dropLast(1)
            unit = ReportUnit.valueOf(previous.substringBefore('/'))
            day = previous.substringAfter('/').ifEmpty { null }
        }
    }
    BackHandler(parents.isNotEmpty(), onBack = up)
    var basis by rememberSaveable { mutableStateOf(AverageBasis.Tracked) }
    var tab by rememberSaveable { mutableStateOf(ReportTab.Summary) }
    var panel by rememberSaveable { mutableStateOf<ReportPanel?>(null) }
    val date = day?.let { minOf(LocalDate.parse(it), today) } ?: today
    val period = unit.period(date, today)
    val previous = unit.previous(date, today)
    var data by remember(period, previous, home.cursor.generation, home.cursor.revision) { mutableStateOf<Pair<Report, Report>?>(null) }
    LedgerRead(period, previous, home.cursor.generation, home.cursor.revision) {
        data = model.store.report(period) to model.store.report(previous)
    }
    // Keep the current tab intact until the first People read is ready. A later tap
    // cancels that switch. Only retain results for this period and ledger version.
    var people by remember(period, home.cursor.generation, home.cursor.revision) {
        mutableStateOf<List<PeopleEvent>?>(null)
    }
    var pending by remember(period, home.cursor.generation) { mutableStateOf(false) }
    fun selectTab(next: ReportTab) {
        pending = next == ReportTab.People && people == null && tab != next
        if (!pending) tab = next
    }
    if ((pending || tab == ReportTab.People) && people == null) {
        LedgerRead(period, home.cursor.generation, home.cursor.revision, onDismiss = { pending = false }) {
            val events = model.store.people(period)
            people = events
            if (pending) selectTab(ReportTab.People)
        }
    }
    val close = { panel = null }
    fun drill(item: Selection) {
        close()
        open(item)
    }
    fun show(target: ReportPanel) { panel = target }
    fun selectPeriod(selected: ReportUnit, target: LocalDate) {
        parents = emptyList()
        unit = selected
        day = target.takeUnless { it == today }?.toString()
        close()
    }
    // Keep the selected report and scroll position while insights or a receipt covers it.
    val scroll = key(tab, period) { rememberScrollState() }
    var insights by rememberSaveable { mutableStateOf(fromReminder) }
    if (insights) {
        val closeInsights = { if (fromReminder) back() else insights = false }
        BackHandler(onBack = closeInsights)
        SpendingInsights(home, model, data, period, closeInsights, ::drill)
        return
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = GastaSize.gutter)) {
        var person by rememberSaveable { mutableStateOf<String?>(null) }
        if (person == null) {
            Top("Analytics", up) {
                IconButton({ show(ReportPanel.About) }) {
                    Icon(painterResource(R.drawable.ic_info), "Analytics glossary")
                }
            }
            Box(Modifier.guide(Tour.Insights)) {
                UnderlinedTabs(ReportTab.entries.map { it.label }, tab.ordinal) { selectTab(ReportTab.entries[it]) }
                if (pending) PendingRead()
            }
            PeriodBar(unit, date, today, { show(ReportPanel.Period) }, { day = it.toString() })
        }
        val reports = data
        val events = people
        if (reports == null || (tab == ReportTab.People && events == null)) LoadingStatus("Preparing Analytics")
        else {
            val summary = Summary(reports.first, reports.second, period, unit, ::drill, ::show) { next, target ->
                parents = parents + (unit.name + "/" + day.orEmpty())
                day = target
                unit = next
            }
            key(tab, period) {
                if (tab == ReportTab.People) {
                    PeopleAnalytics(home.position.catalog, requireNotNull(events), unit.label(date, today), person, { person = it }, details)
                } else Column(Modifier.weight(1f).verticalScroll(scroll).padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    when (tab) {
                        ReportTab.Summary -> summary.Overview(home, { insights = true }, ::selectTab)
                        ReportTab.Spending -> summary.Spending(home.position.catalog, basis)
                        ReportTab.Budget -> summary.Budget()
                        ReportTab.CashFlow -> summary.CashFlow(home.position)
                        ReportTab.People -> Unit
                    }
                }
            }
            when (panel) {
                null -> Unit
                ReportPanel.Period -> PeriodChooser(unit, date, today, close, ::selectPeriod)
                ReportPanel.Spending -> summary.SpendingDetails(close)
                ReportPanel.Average -> summary.AveragePanel(basis, { basis = it }, close)
                ReportPanel.Loans -> LoanExplanation(close)
                ReportPanel.About -> summary.Glossary(close)
            }
        }
    }
}
