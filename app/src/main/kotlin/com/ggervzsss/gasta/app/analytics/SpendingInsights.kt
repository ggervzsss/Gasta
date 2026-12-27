package com.ggervzsss.gasta.app.analytics

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.settings.LocalPreferences
import com.ggervzsss.gasta.ledger.*
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CancellationException

private val DayOfWeek.label get() = getDisplayName(TextStyle.FULL, Locale.ENGLISH)

@Composable
internal fun Summary.SpendingInsights(home: Dashboard, model: GastaModel) {
    val settings = LocalPreferences.current
    if (report.through.toString() != home.today || unit == ReportUnit.Year ||
        !settings.spendingPatterns && !settings.spendingEstimates) return
    val head = home.cursor
    var asOf by remember(head.generation, head.revision) { mutableStateOf(model.clock.instant()) }
    LifecycleResumeEffect(Unit) {
        asOf = model.clock.instant()
        onPauseOrDispose { }
    }
    var data by remember(head.generation, head.revision, asOf) { mutableStateOf<SpendingOutlook?>(null) }
    LaunchedEffect(head.generation, head.revision, asOf) {
        try {
            data = model.store.spendingOutlook(asOf, head)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // A very large historical sum or failed read must not hide the selected report.
        }
    }
    val outlook = data?.takeIf { it.today == report.through } ?: return
    if (settings.spendingEstimates) Estimates(outlook)
    if (settings.spendingPatterns) Patterns(outlook, settings.expenseSuggestions)
}

@Composable
private fun Summary.Estimates(outlook: SpendingOutlook) {
    val today = outlook.today
    val estimate = outlook.estimate(outlook.todaySpent, today)
    if (estimate == null) {
        if (unit == ReportUnit.Month && report.spending > 0L && outlook.remainingToday == null) {
            Caption("To estimate today’s spending, Gasta needs at least three tracked ${today.dayOfWeek.label}s in the last eight weeks, including one in the last two.")
            Rule()
        }
        return
    }
    val end = unit.move(today, 1).minusDays(1)
    val projection = if (end > today) outlook.estimate(report.spending, end) else null
    var details by rememberSaveable { mutableStateOf(false) }
    Heading("Spending estimates", "How it works") { details = true }
    Line("By the end of today", money(estimate))
    if (projection != null) Line(if (unit == ReportUnit.Month) "By month end" else "By week end", money(projection))
    Caption("Before refunds. Today’s estimate uses ${outlook.matchingDays} tracked ${today.dayOfWeek.label}s.")
    Rule()
    if (details) Panel("Spending estimates", { details = false }, details = true) {
        Line("Spent today", money(outlook.todaySpent))
        Line("Estimated for the rest of today", money(estimate - outlook.todaySpent))
        Text("Gasta looks at what you spent after this time on tracked ${today.dayOfWeek.label}s in the last eight weeks. The middle amount is the estimate for the rest of today, until 4 AM in Manila.")
        Text("A day counts if you set a budget or recorded personal spending. Gasta skips missing days. Incomplete records can affect the estimates.")
        if (projection != null) {
            Text("For each remaining day through ${end.format(shortDate)}, Gasta adds the typical spending for that weekday.")
        }
        if (end > today && projection == null) Text("A longer estimate needs at least three recent examples of each remaining weekday.")
        Heading("Typical daily spending")
        for (day in DayOfWeek.entries) outlook.typical[day]?.let { Line(day.label, money(it)) }
        Primary("Done") { details = false }
    }
}

@Composable
private fun Summary.Patterns(outlook: SpendingOutlook, showNotes: Boolean) {
    val week = outlook.weeklyChange
    val repeated = outlook.repeat?.takeIf { showNotes }
    if (week == null && repeated == null) return
    Heading("Spending patterns")
    if (week != null) {
        val more = if (week.difference > 0) "more" else "less"
        val window = Period(outlook.today.minusWeeks(1).toString(), outlook.today.minusDays(1).toString())
        Caption("You spent ${money(abs(week.difference))} $more than usual in the last seven complete budget days. The median across ${week.weeks} earlier weeks was ${money(week.usual)}.")
        ReportRow(window.range(), money(week.recent)) { show("Personal spending", ReportLine.Gross, window) }
    }
    if (repeated != null) {
        Text(repeated.note, style = MaterialTheme.typography.titleSmall)
        Caption("You recorded this ${money(repeated.cents)} expense on ${repeated.days} of the last 28 days. Save it as a Quick Add preset to enter it faster.")
        Rule()
    }
}

@Composable
private fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 6.dp))
}

@Composable
internal fun Summary.CategoryInsight(catalog: Catalog) {
    if (!LocalPreferences.current.spendingPatterns) return
    val change = remember(report, previous) { report.largestCategoryChange(previous) } ?: return
    val name = catalog.category(change.id)?.name ?: return
    val direction = if (change.difference > 0) "more" else "less"
    val earlier = Period(previous.from.toString(), previous.through.toString())
    Heading("Largest category change")
    Caption("Before refunds, you recorded ${money(abs(change.difference))} $direction for $name than in ${earlier.range()}.")
    ReportRow("Review $name", money(report.categories.getValue(SpendingCategory.Custom(change.id)))) {
        open(Selection(name, period, ReportLine.Gross, change.id))
    }
}
