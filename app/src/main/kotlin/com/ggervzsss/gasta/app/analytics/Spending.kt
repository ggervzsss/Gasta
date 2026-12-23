package com.ggervzsss.gasta.app.analytics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate

@Composable
internal fun Summary.Spending(catalog: Catalog, basis: AverageBasis, net: Boolean) {
    val r = report
    val comparison = Period(previous.from.toString(), previous.through.toString())
    val trend = when {
        masked -> ""
        previous.net <= 0 -> "Compare with previous period"
        previous.net == r.net -> "Same as previous period"
        else -> percentage(kotlin.math.abs(r.net - previous.net), previous.net) +
            (if (r.net > previous.net) " higher than " else " lower than ") + comparison.range()
    }
    ReportHero("My spending", display(r.net), trend) { panel("My spending") }
    Trend(false)
    if (unit != ReportUnit.Day) {
        val high = r.highestDay
        PairOfStats("Daily average", r.average(basis, net)?.let { display(it) } ?: "—", "Highest day",
            high?.let { display(r.daily.getValue(it).spending) } ?: "—",
            { panel("Daily average") }, { showDay(high) })
    }
    Heading("Categories", "All entries") { show("My spending", ReportLine.Net) }
    if (r.refund > 0) Text("Before refunds · " + display(r.spending), style = MaterialTheme.typography.bodySmall)
    if (r.categories.isEmpty()) Text("No personal spending in this period.", style = MaterialTheme.typography.bodyMedium)
    r.categories.entries.sortedByDescending { it.value }.forEach { (key, amount) ->
        val category = (key as? SpendingCategory.Custom)?.let { catalog.category(it.id) }
        val (name, line, art) = when (key) {
            SpendingCategory.Interest -> Triple("Interest paid", ReportLine.InterestPaid, R.drawable.art_interest)
            SpendingCategory.Gifts -> Triple("Gifts", ReportLine.Gifts, R.drawable.art_gift)
            SpendingCategory.General -> Triple("General", ReportLine.General, R.drawable.art_receipt)
            is SpendingCategory.Custom -> Triple(category?.name ?: "Previous category", ReportLine.Gross,
                catalogArt[category?.icon] ?: R.drawable.art_tag)
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).clickable {
            open(Selection(name, period, line, (key as? SpendingCategory.Custom)?.id))
        }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Illustration(art, 35.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Line(if (masked) name else name + "  " + percentage(amount, r.spending), display(amount))
                if (!masked) AmountProgress(amount, r.spending)
            }
        }
    }
    if (r.refund > 0) item("Refunds", r.refund, ReportLine.Refunds)
    Heading("Spending details")
    ReportRow("How it adds up", display(r.net)) { panel("My spending") }
    if (unit != ReportUnit.Day) {
        r.lowestDay?.let { low ->
            ReportRow("Lowest tracked day · " + low.format(shortDate), display(r.daily.getValue(low).spending)) {
                showDay(low)
            }
        }
    }
}

private fun Summary.showDay(day: LocalDate?) {
    if (day == null) panel("Daily average")
    else show(day.format(fullDate), ReportLine.Gross, Period(day.toString(), day.toString()))
}

@Composable
internal fun Summary.SpendingDetails(close: () -> Unit) {
    Panel("My spending", close) {
        CenterTotal(period.range(), display(report.net), "After refunds")
        item("My share of purchases", report.spending, ReportLine.Gross)
        item("My refunds", -report.refund, ReportLine.Refunds)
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
    basis: AverageBasis, net: Boolean, changeBasis: (AverageBasis) -> Unit, changeNet: (Boolean) -> Unit, close: () -> Unit,
) {
    Panel("Daily average", close) {
        val count = report.dayCount(basis)
        val caption = if (count == 0L) "No days for this average" else
            display(if (net) report.net else report.spending) + " ÷ " + count + if (count == 1L) " day" else " days"
        CenterTotal(period.range(), report.average(basis, net)?.let { display(it) } ?: "—", caption)
        OptionStrip(listOf("Before refunds", "After refunds"), if (net) 1 else 0) { changeNet(it == 1) }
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
