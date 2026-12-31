package com.ggervzsss.gasta.app.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.settings.LocalPreferences
import com.ggervzsss.gasta.ledger.*
import java.time.Instant
import kotlin.math.abs

@Composable
internal fun SpendingInsights(
    home: Dashboard, model: GastaModel, outlook: SpendingOutlook?, reports: Pair<Report, Report>?, period: Period,
    back: () -> Unit, open: (Selection) -> Unit, preferences: () -> Unit,
) {
    val settings = LocalPreferences.current
    Page("Spending insights", back, action = {
        IconButton(preferences) {
            Icon(painterResource(R.drawable.ic_settings), "Personalization")
        }
    }, gap = 5.dp) {
        if (!settings.spendingEstimates && !settings.spendingPatterns) {
            StatusMessage(R.drawable.art_spending_insights, "Spending insights are off",
                "Turn on patterns or estimates to see your insights here.") {
                TextButton(preferences) { Text("Open Personalization") }
            }
        } else {
            InsightContent(home, model, outlook, reports, period, open)
        }
    }
}

// Own the last valid result above the nested page host. Returning from
// preferences or receipts can refresh it without collapsing the scroll range.
@Composable
internal fun rememberOutlook(home: Dashboard, model: GastaModel, visible: Boolean): SpendingOutlook? {
    val head = home.cursor
    val settings = LocalPreferences.current
    var data by remember(head.generation, head.revision, home.today) { mutableStateOf<SpendingOutlook?>(null) }
    if (visible && (settings.spendingEstimates || settings.spendingPatterns)) {
        var asOf by remember(head.generation, head.revision, home.today) { mutableStateOf<Instant?>(null) }
        LifecycleResumeEffect(head.generation, head.revision, home.today) {
            asOf = model.clock.instant()
            onPauseOrDispose { }
        }
        asOf?.let { time ->
            LedgerRead(head.generation, head.revision, home.today, time) {
                model.store.spendingOutlook(time, head)?.takeIf { it.today.toString() == home.today }?.let { data = it }
            }
        }
    }
    return data
}

@Composable
private fun InsightContent(
    home: Dashboard, model: GastaModel, outlook: SpendingOutlook?, reports: Pair<Report, Report>?, period: Period, open: (Selection) -> Unit,
) {
    val settings = LocalPreferences.current
    if (outlook == null || outlook.today.toString() != home.today || (settings.spendingPatterns && reports == null)) {
        LoadingStatus("Preparing spending insights")
        return
    }
    if (settings.spendingEstimates) SpendingEstimates(outlook)
    if (!settings.spendingPatterns) return
    if (reports != null) SpendingPatterns(outlook, reports.first, reports.second, home.position.catalog, period, open)
    if (settings.expenseSuggestions) outlook.repeat?.let { RecurringExpense(it, home, model) }
}

@Composable
internal fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private enum class Comparison { Week, Category, Unusual }

@Composable
private fun SpendingPatterns(
    outlook: SpendingOutlook, report: Report, previous: Report, catalog: Catalog,
    period: Period, open: (Selection) -> Unit,
) {
    val week = outlook.weeklyChange
    val change = remember(report, previous) { report.largestCategoryChange(previous) }
    val category = catalog.category(change?.id)
    val unusual = outlook.unusual
    val kind = catalog.category(unusual?.category)
    val merged = unusual != null && kind != null && kind.id == category?.id &&
        unusual.date in report.from..report.through
    var comparison by rememberSaveable(period, outlook.today) { mutableStateOf<Comparison?>(null) }
    val close = { comparison = null }
    Heading("Spending patterns")
    if (week == null && category == null && kind == null) {
        Caption("No clear changes yet. Gasta compares complete weeks and categories with enough tracked days.")
    }
    if (week != null) {
        val window = Period(outlook.today.minusWeeks(1).toString(), outlook.today.minusDays(1).toString())
        val difference = money(abs(week.difference)) + if (week.difference > 0) " more" else " less"
        ActionRow(R.drawable.art_menu_analytics, "Weekly spending",
            "You spent $difference than usual · ${window.range()}") { comparison = Comparison.Week }
        if (comparison == Comparison.Week) Panel("Weekly spending", close, details = true) {
            val finish = sheetFinish()
            Line(window.range(), money(week.recent))
            Line("Usual week", money(week.usual))
            Line("Difference", difference)
            outlook.weeklyReceipts?.let {
                Caption("You recorded ${it.recent} spending receipts. Your usual weekly count is about ${it.usual}.")
            }
            Caption("Compared with the median of ${week.weeks} earlier weeks with all seven days tracked.")
            Primary("View receipts") {
                finish {
                    close()
                    open(Selection("Personal spending", window, ReportLine.Gross))
                }
            }
        }
    }
    if (change != null && category != null) {
        if (week != null) Rule()
        val key = SpendingCategory.Custom(change.id)
        val earlier = Period(previous.from.toString(), previous.through.toString())
        val direction = if (change.difference > 0) "Up" else "Down"
        val difference = "$direction ${money(abs(change.difference))}"
        val range = if (report.through == outlook.today) "" else period.range() + " · "
        ActionRow(catalogArt[category.icon] ?: R.drawable.art_tag, category.name,
            "$range$difference compared with ${earlier.range()}.") { comparison = Comparison.Category }
        if (comparison == Comparison.Category) Panel(category.name, close, details = true) {
            val finish = sheetFinish()
            Line(period.range(), money(report.categories.getValue(key)))
            Line(earlier.range(), money(previous.categories.getValue(key)))
            Line("Difference", difference)
            val recentCount = report.categoryReceipts.getValue(key)
            val priorCount = previous.categoryReceipts.getValue(key)
            Caption(when {
                recentCount == priorCount -> "The receipt count stayed at $recentCount. The average amount went ${if (change.difference > 0) "up" else "down"}."
                recentCount < priorCount -> "You recorded fewer receipts, down from $priorCount to $recentCount."
                else -> "You recorded more receipts, up from $priorCount to $recentCount."
            })
            val currentAverage = money(requireNotNull(report.averageReceipt(key)))
            val previousAverage = money(requireNotNull(previous.averageReceipt(key)))
            Line("Average per receipt", "$currentAverage vs $previousAverage")
            Caption("The selected period comes first. Both cover the same number of days. Amounts are before refunds.")
            if (merged) UnusualDetail(unusual, outlook)
            TextButton({
                finish {
                    close()
                    open(Selection(category.name, earlier, ReportLine.Gross, category.id))
                }
            }) { Text("View earlier receipts") }
            Primary("View receipts") {
                finish {
                    close()
                    open(Selection(category.name, period, ReportLine.Gross, category.id))
                }
            }
        }
    }
    if (!merged && unusual != null && kind != null) {
        if (category != null || week != null) Rule()
        val day = Period(unusual.date.toString(), unusual.date.toString())
        ActionRow(catalogArt[kind.icon] ?: R.drawable.art_tag, "Unusual purchase",
            "${kind.name} · ${money(unusual.cents)} on ${day.range()}") { comparison = Comparison.Unusual }
        if (comparison == Comparison.Unusual) Panel(kind.name, close, details = true) {
            val finish = sheetFinish()
            UnusualDetail(unusual, outlook)
            Primary("View receipts") {
                finish {
                    close()
                    open(Selection(kind.name, day, ReportLine.Gross, kind.id))
                }
            }
        }
    }
}

@Composable
private fun UnusualDetail(item: UnusualPurchase, outlook: SpendingOutlook) {
    val date = Period(item.date.toString(), item.date.toString())
    val earlier = Period(outlook.today.minusDays(55).toString(), outlook.today.minusDays(7).toString())
    Heading("Unusual purchase")
    Line(date.range(), money(item.cents))
    Line("Typical purchase", money(item.median))
    Caption("Based on the median of ${item.examples} purchases in this category from ${earlier.range()}. Shared purchases and linked payments are excluded.")
}
