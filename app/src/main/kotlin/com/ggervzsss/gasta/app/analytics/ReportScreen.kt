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
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate

@Composable
fun ReportScreen(home: Dashboard, model: GastaModel, back: () -> Unit, details: (String) -> Unit) {
    var selection by rememberSaveable(stateSaver = selectionSaver) { mutableStateOf<Selection?>(null) }
    val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val chosen = selection
    if (chosen != null) {
        BackHandler { selection = null }
        Contributions(model, home, chosen, { selection = null }, details)
    } else holder.SaveableStateProvider("summary") {
        ReportSummary(home, model, back) { selection = it }
    }
}

@Composable
private fun ReportSummary(home: Dashboard, model: GastaModel, back: () -> Unit, open: (Selection) -> Unit) {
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
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var masked by rememberSaveable { mutableStateOf(false) }
    var panel by rememberSaveable { mutableStateOf<ReportPanel?>(null) }
    val date = day?.let { minOf(LocalDate.parse(it), today) } ?: today
    val period = unit.period(date, today)
    val previous = unit.previous(date, today)
    var data by remember(period, previous, home.cursor.revision) { mutableStateOf<Pair<Report, Report>?>(null) }
    LedgerRead(period, previous, home.cursor.revision) {
        data = model.store.report(period) to model.store.report(previous)
    }
    val close = { panel = null }
    var requested by rememberSaveable { mutableStateOf<ReportPanel?>(null) }
    var pending by remember { mutableStateOf<Selection?>(null) }
    fun drill(item: Selection) {
        close()
        if (masked) pending = item else open(item)
    }
    fun show(target: ReportPanel) {
        if (masked && (target == ReportPanel.Spending || target == ReportPanel.Average)) {
            requested = target
            panel = ReportPanel.Reveal
        }
        else panel = target
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = GastaSize.gutter)) {
        Top("Analytics", up) {
            IconButton({ masked = !masked }) {
                Icon(painterResource(if (masked) R.drawable.ic_eye_off else R.drawable.ic_eye),
                    if (masked) "Show amounts" else "Hide amounts")
            }
            IconButton({ show(ReportPanel.About) }) {
                Icon(painterResource(R.drawable.ic_info), "About Analytics")
            }
        }
        UnderlinedTabs(listOf("Spending", "Budget", "Cash flow"), tab) { tab = it }
        PeriodBar(unit, date, today, { show(ReportPanel.Period) }) { day = it.toString() }
        val reports = data
        if (reports == null) LoadingStatus("Preparing Analytics")
        else {
            val summary = Summary(reports.first, reports.second, period, unit, masked, ::drill, ::show) { next, target ->
                parents = parents + (unit.name + "/" + day.orEmpty())
                day = target
                unit = next
            }
            key(tab, period) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    when (tab) {
                        0 -> summary.Spending(home.position.catalog, basis)
                        1 -> summary.Budget()
                        else -> summary.CashFlow(home.position)
                    }
                }
            }
            when (panel) {
                null, ReportPanel.Reveal -> Unit
                ReportPanel.Period -> PeriodChooser(unit, date, today, close) { selected, target ->
                    parents = emptyList()
                    unit = selected
                    day = target.takeUnless { it == today }?.toString()
                    close()
                }
                ReportPanel.Spending -> summary.SpendingDetails(close)
                ReportPanel.Average -> summary.AveragePanel(basis, { basis = it }, close)
                ReportPanel.Loans, ReportPanel.About -> ExplainReport(panel == ReportPanel.Loans, close)
            }
        }
    }
    if (pending != null || panel == ReportPanel.Reveal) {
        Panel("Amounts hidden", { pending = null; requested = null; close() }) {
            Text("Show amounts in Analytics to view the breakdown.")
            Primary("Show amounts") {
                masked = false
                panel = requested
                requested = null
                pending?.let(open)
                pending = null
            }
        }
    }
}
