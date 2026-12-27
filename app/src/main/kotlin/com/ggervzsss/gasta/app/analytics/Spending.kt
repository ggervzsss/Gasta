package com.ggervzsss.gasta.app.analytics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate

@Composable
internal fun Summary.Spending(catalog: Catalog, basis: AverageBasis) {
    val r = report
    val comparison = Period(previous.from.toString(), previous.through.toString())
    val trend = when {
        previous.net <= 0 -> "Compare with previous period"
        previous.net == r.net -> "Same as previous period"
        else -> percentage(kotlin.math.abs(r.net - previous.net), previous.net) +
            (if (r.net > previous.net) " higher than " else " lower than ") + comparison.range()
    }
    ReportHero("My spending", display(r.net), trend) { panel(ReportPanel.Spending) }
    Trend(false)
    if (unit != ReportUnit.Day) {
        val high = r.highestDay
        PairOfStats("Daily average", r.average(basis, net = true)?.let { display(it) } ?: "—", "Highest day",
            high?.let { display(r.daily.getValue(it).spending) } ?: "—",
            { panel(ReportPanel.Average) }, { showDay(high) })
    }
    CategoryInsight(catalog)
    Heading("Categories", "All entries") { show("My spending", ReportLine.Net) }
    Categories(catalog)
    Heading("Spending details")
    ReportRow("How it adds up", display(r.net)) { panel(ReportPanel.Spending) }
    if (unit != ReportUnit.Day) {
        r.lowestDay?.let { low ->
            ReportRow("Lowest tracked day · " + low.format(shortDate), display(r.daily.getValue(low).spending)) {
                showDay(low)
            }
        }
    }
}

@Composable
internal fun Summary.Categories(catalog: Catalog, compact: Boolean = false) {
    val r = report
    if (r.categories.isEmpty()) Text("No personal spending in this period.", style = MaterialTheme.typography.bodyMedium)
    val ranked = remember(r.categories) { r.categories.entries.sortedByDescending { it.value } }
    val visible = if (compact) ranked.take(5) else ranked
    visible.forEach { (key, amount) ->
        val category = (key as? SpendingCategory.Custom)?.let { catalog.category(it.id) }
        val (name, line, art) = when (key) {
            SpendingCategory.Fees -> Triple("Financing fees", ReportLine.FinancingFees, R.drawable.art_receipt)
            SpendingCategory.Interest -> Triple("Interest paid", ReportLine.InterestPaid, R.drawable.art_interest)
            SpendingCategory.Gifts -> Triple("Gifts", ReportLine.Gifts, R.drawable.art_gift)
            SpendingCategory.General -> Triple("General", ReportLine.General, R.drawable.art_receipt)
            is SpendingCategory.Custom -> Triple(category?.name ?: "Previous category", ReportLine.Gross,
                catalogArt[category?.icon] ?: R.drawable.art_tag)
        }
        Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 52.dp else 62.dp).clickable {
            open(Selection(name, period, line, (key as? SpendingCategory.Custom)?.id))
        }.padding(vertical = if (compact) 6.dp else 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Illustration(art, size = 35.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                if (compact) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f).padding(end = 6.dp), style = MaterialTheme.typography.titleSmall)
                    Text(display(amount), style = MaterialTheme.typography.titleSmall)
                } else Line(name + "  " + percentage(amount, r.spending), display(amount))
                AmountProgress(amount, r.spending)
            }
        }
    }
}

private fun Summary.showDay(day: LocalDate?) {
    if (day == null) panel(ReportPanel.Average)
    else show(day.format(fullDate), ReportLine.Gross, Period(day.toString(), day.toString()))
}

@Composable
internal fun Summary.SpendingDetails(close: () -> Unit) {
    Panel("My spending", close, details = true) {
        CenterTotal(period.range(), display(report.net), "Net spending")
        if (report.refund != 0L) {
            ReportItem("My share of purchases", report.spending, ReportLine.Gross)
            Line("Prior credits", display(-report.refund))
        }
        Text("Your share includes borrowed funds, interest paid and gifts. Advances to others, principal and transfers are excluded.",
            style = MaterialTheme.typography.bodyMedium)
        Heading("Period comparison")
        Line(period.range(), display(report.net))
        Line(Period(previous.from.toString(), previous.through.toString()).range(), display(previous.net))
        Line("Difference", display(report.net - previous.net, true))
        Primary("View spending entries") { show("My spending", ReportLine.Net) }
    }
}

@Composable
internal fun CenterTotal(label: String, value: String, caption: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.headlineMedium, color = LocalGastaColors.current.amount)
        Text(caption, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
    Rule()
}

@Composable
internal fun Summary.AveragePanel(
    basis: AverageBasis, changeBasis: (AverageBasis) -> Unit, close: () -> Unit,
) {
    Panel("Daily average", close, details = true) {
        val count = report.dayCount(basis)
        val caption = if (count == 0L) "No days for this average" else
            display(report.net) + " ÷ " + count + if (count == 1L) " day" else " days"
        CenterTotal(period.range(), report.average(basis, net = true)?.let { display(it) } ?: "—", caption)
        AverageBasis.entries.forEach { b ->
            val detail = when (b) {
                AverageBasis.Tracked -> "Days with a budget or personal spending"
                AverageBasis.Calendar -> "All dates in the period through today"
                AverageBasis.Spending -> "Days with gross personal spending"
            }
            Choice(b.name + " days", detail + " · " + report.dayCount(b), basis == b) { changeBasis(b) }
        }
        Primary("Done", click = close)
    }
}
