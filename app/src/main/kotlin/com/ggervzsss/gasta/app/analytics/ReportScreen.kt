package com.ggervzsss.gasta.app.analytics

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.activity.PendingRead
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.app.settings.LocalPreferences
import com.ggervzsss.gasta.app.settings.PersonalizationScreen
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate

internal enum class ReportTab(val label: String) {
    Summary("Summary"), Spending("Spending"), Budget("Budget"), CashFlow("Cash flow"), People("People")
}

private sealed interface ReportPage {
    data object Tabs : ReportPage
    data class Person(val id: String) : ReportPage
    data object Insights : ReportPage
    data object Preferences : ReportPage
    data class Entries(val selection: Selection) : ReportPage
}

private data class ReportWindow(
    val unit: ReportUnit, val date: LocalDate, val today: LocalDate,
) {
    val period = unit.period(date, today)
    val previous = unit.previous(date, today)
}

private data class LoadedReport(
    val window: ReportWindow, val report: Report, val previous: Report?, val people: List<PeopleEvent>?,
)

@Composable
fun ReportScreen(
    home: Dashboard, model: GastaModel, back: () -> Unit, fromReminder: Boolean = false, details: (String) -> Unit,
) {
    var selection by rememberSaveable(stateSaver = selectionSaver) { mutableStateOf<Selection?>(null) }
    val today = LocalDate.parse(home.today)
    var day by rememberSaveable { mutableStateOf<String?>(null) }
    var requestedUnit by rememberSaveable { mutableStateOf(ReportUnit.Month) }
    // Only Year → Month → Day (or Week → Day) can be drilled into.
    var parents by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var requestedParents by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var basis by rememberSaveable { mutableStateOf(AverageBasis.Tracked) }
    var tab by rememberSaveable { mutableStateOf(ReportTab.Summary) }
    var panel by rememberSaveable { mutableStateOf<ReportPanel?>(null) }
    val target = ReportWindow(requestedUnit, day?.let { minOf(LocalDate.parse(it), today) } ?: today, today)
    // Keep the old period label, chart and amounts together while navigating.
    // A changed ledger must never reuse the old financial snapshot.
    var loaded by remember(home.cursor.generation, home.cursor.revision) { mutableStateOf<LoadedReport?>(null) }
    var pending by remember { mutableStateOf<ReportTab?>(null) }
    fun selectTab(next: ReportTab) {
        val missing = if (next == ReportTab.People) loaded?.people == null else loaded?.previous == null
        pending = next.takeIf { missing && tab != next }
        if (pending == null) tab = next
    }
    val needsPeople = (pending ?: tab) == ReportTab.People
    val current = loaded
    val window = current?.window ?: target
    val unit = window.unit
    val date = window.date
    val period = window.period
    val waiting = target != window
    fun request(next: ReportUnit, at: LocalDate, history: List<String>) {
        pending = null
        requestedUnit = next
        day = at.takeUnless { it == today }?.toString()
        requestedParents = history
        if (next == unit && at == date) parents = history
    }
    fun cancelNavigation() {
        pending = null
        if (waiting) request(unit, date, parents)
    }
    val up = {
        when {
            waiting -> cancelNavigation()
            parents.isEmpty() -> back()
            else -> {
                val previous = parents.last()
                request(ReportUnit.valueOf(previous.substringBefore('/')),
                    LocalDate.parse(previous.substringAfter('/')), parents.dropLast(1))
            }
        }
    }
    if (current == null || waiting || pending != null || (needsPeople && current.people == null)) {
        LedgerRead(target, needsPeople, home.cursor.generation, home.cursor.revision, onDismiss = ::cancelNavigation) {
            // People shares the current scan with the glossary. A tab switch
            // within the same period only needs the missing people events.
            val cache = current?.takeIf { it.window == target }
            val combined = if (needsPeople && cache == null) model.store.reportWithPeople(target.period) else null
            val report = cache?.report ?: combined?.first ?: model.store.report(target.period)
            val previous = cache?.previous ?: if (needsPeople) null else model.store.report(target.previous)
            val people = cache?.people ?: combined?.second ?: if (needsPeople) model.store.people(target.period) else null
            parents = requestedParents
            loaded = LoadedReport(target, report, previous, people)
            pending?.let { selectTab(it) }
        }
    }
    val close = { panel = null }
    fun drill(item: Selection) {
        close()
        cancelNavigation()
        selection = item
    }
    fun show(target: ReportPanel) { pending = null; panel = target }
    fun selectPeriod(selected: ReportUnit, target: LocalDate) {
        request(selected, target, emptyList())
        close()
    }
    // Keep the selected report and scroll position while insights or a receipt covers it.
    var insights by rememberSaveable { mutableStateOf(fromReminder) }
    var preferences by rememberSaveable { mutableStateOf(false) }
    var person by rememberSaveable { mutableStateOf<String?>(null) }
    var sort by rememberSaveable(period) { mutableStateOf<ShareKind?>(null) }
    val path = buildList {
        if (!fromReminder) add(ReportPage.Tabs)
        person?.let { add(ReportPage.Person(it)) }
        if (insights) add(ReportPage.Insights)
        if (preferences) add(ReportPage.Preferences)
        selection?.let { add(ReportPage.Entries(it)) }
    }
    val outlook = rememberOutlook(home, model, path.last() == ReportPage.Insights)
    BackHandler(path.last() == ReportPage.Tabs && (waiting || parents.isNotEmpty()), onBack = up)
    fun exit() {
        when (path.last()) {
            is ReportPage.Entries -> selection = null
            ReportPage.Preferences -> preferences = false
            ReportPage.Insights -> if (fromReminder) back() else insights = false
            is ReportPage.Person -> person = null
            ReportPage.Tabs -> up()
        }
    }
    NestedPages(path, ::exit) { screen ->
        when (screen) {
            is ReportPage.Entries -> {
                Contributions(model, home, screen.selection, ::exit, details)
                return@NestedPages
            }
            ReportPage.Preferences -> {
                PersonalizationScreen(LocalPreferences.current, ::exit) { model.preferences(it) }
                return@NestedPages
            }
            ReportPage.Insights -> {
                SpendingInsights(home, model, outlook, current?.let { data -> data.previous?.let { data.report to it } }, period, ::exit, ::drill) { preferences = true }
                return@NestedPages
            }
            else -> Unit
        }
        val shownPerson = (screen as? ReportPage.Person)?.id
        val swipes = if (screen == ReportPage.Tabs) Modifier.reportSwipes(tab, ::selectTab) else Modifier
        Column(Modifier.fillMaxSize().then(swipes).systemBarsPadding().padding(horizontal = GastaSize.gutter)) {
            if (shownPerson == null) {
                Top("Analytics", up) {
                    IconButton({ show(ReportPanel.About) }) {
                        Icon(painterResource(R.drawable.ic_info), "Analytics glossary")
                    }
                }
                Box(Modifier.guide(Tour.Insights)) {
                    UnderlinedTabs(ReportTab.entries.map { it.label }, tab.ordinal) { selectTab(ReportTab.entries[it]) }
                    if (pending != null || waiting) PendingRead()
                }
                val base = if (target.unit == unit) target.date else date
                PeriodBar(unit, date, today, base, { show(ReportPanel.Period) }) {
                    request(unit, minOf(it, today), parents)
                }
            }
            val events = current?.people
            if (current == null || (tab == ReportTab.People && events == null)) LoadingStatus("Preparing Analytics")
            else {
                val summary = Summary(current.report, current.previous, period, unit, ::drill, ::show) { next, target ->
                    request(next, LocalDate.parse(target), parents + (unit.name + "/" + date))
                }
                key(tab, period) {
                    if (tab == ReportTab.People) {
                        PeopleAnalytics(home.position.catalog, requireNotNull(events), unit.label(date, today),
                            shownPerson, { cancelNavigation(); person = it }, details, sort) { sort = it }
                    } else Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        when (tab) {
                            ReportTab.Summary -> summary.Overview(home, { cancelNavigation(); insights = true }, ::selectTab)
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
}

/** Use the same pending-read path as taps. A pager would reveal People
 * before its data arrives and compose multiple live charts and pickers. */
@Composable
private fun Modifier.reportSwipes(tab: ReportTab, select: (ReportTab) -> Unit): Modifier {
    val change by rememberUpdatedState(select)
    val layoutDirection = LocalLayoutDirection.current
    return pointerInput(tab, layoutDirection) {
        var distance = 0f
        detectHorizontalDragGestures(
            onDragStart = { distance = 0f },
            onDragEnd = {
                val forward = if (layoutDirection == LayoutDirection.Ltr) -distance else distance
                val step = when {
                    forward >= 48.dp.toPx() -> 1
                    forward <= -48.dp.toPx() -> -1
                    else -> 0
                }
                if (step != 0) ReportTab.entries.getOrNull(tab.ordinal + step)?.let(change)
            },
        ) { _, dx -> distance += dx }
    }
}
