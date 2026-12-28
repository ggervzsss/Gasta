package com.ggervzsss.gasta.app.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private val DayOfWeek.label get() = getDisplayName(TextStyle.FULL, Locale.ENGLISH)

@Composable
internal fun SpendingEstimates(outlook: SpendingOutlook) {
    val today = outlook.today
    val day = today.dayOfWeek.label
    val estimate = outlook.estimate(outlook.todaySpent, today)
    if (estimate == null) {
        Heading("Spending estimates")
        Caption(if (outlook.matchingDays == 0)
            "Gasta needs at least three tracked ${day}s in the past eight weeks, including one in the past two."
            else "Today’s estimate is too large to display.")
        return
    }
    val week = outlook.weekEstimate
    val month = outlook.monthEstimate
    var details by rememberSaveable { mutableStateOf(false) }
    Heading("Spending estimates", "How it works") { details = true }
    val colors = LocalGastaColors.current
    val large = LocalDensity.current.fontScale > 1.2f
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
        .glassPanel(colors.dark, GastaSize.cardRadius).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("By the end of today", style = MaterialTheme.typography.titleSmall)
                Text(money(estimate), style = MaterialTheme.typography.headlineMedium, color = colors.amount,
                    autoSize = TextAutoSize.StepBased(14.sp, 31.sp, 1.sp), maxLines = 1)
                Caption("${money(outlook.todaySpent)} spent so far")
            }
            if (!large && money(estimate).length <= 13) Illustration(R.drawable.art_spending_insights, size = 54.dp)
        }
        if (week != null || month != null) {
            Rule()
            if (large || week == null || month == null || maxOf(money(week).length, money(month).length) > 11) {
                week?.let { Line("By week end", money(it)) }
                month?.let { Line("By month end", money(it)) }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Projection("By week end", week)
                    VerticalDivider(Modifier.height(44.dp), color = colors.hairline)
                    Projection("By month end", month)
                }
            }
        }
    }
    Caption("Before refunds · Based on the past 8 weeks")
    if (details) Panel("How estimates work", { details = false }, details = true) {
        Line("Spent today", money(outlook.todaySpent))
        Line("Estimated for the rest of today", money(estimate - outlook.todaySpent))
        if (outlook.budgetIncrease > 0L) {
            Line("Increase for a larger budget", money(outlook.budgetIncrease))
            Caption("You started with more than usual. On similar days you also spent more after this time.")
        }
        if (outlook.billsDue.isNotEmpty()) {
            outlook.billsDue[today]?.let { Line("Unpaid bills due today", money(it)) }
            Caption("On each due date, Gasta uses the higher of expected spending and unpaid bills with known amounts. Paying a bill updates the estimate.")
        }
        Text("Gasta checks what you spent after this time on ${outlook.matchingDays} tracked ${day}s in the last eight weeks. Your budget day ends at 4 AM in Manila.")
        val range = outlook.usualRemaining
        if (range == null) {
            Text("The middle amount is the starting estimate for the rest of today.")
        } else {
            if (range.first != range.last) {
                Line("Past spending after this time", "${money(range.first)} – ${money(range.last)}")
                Caption("This range leaves out the highest and lowest amounts. Today can fall outside it.")
            }
            val group = if (today.dayOfWeek.value > 5) "weekends" else "weekdays"
            Text("With enough history, Gasta balances the middle amount for ${day}s with the usual amount for ${group}. A single unusually high or low day has less influence.")
        }
        if (outlook.completeWeeks >= 3) {
            Text("For later days, Gasta compares the same stretch of days across ${outlook.completeWeeks} fully tracked weeks." +
                if (outlook.completeWeeks >= 5) " It leaves out the highest and lowest totals and averages the rest." else " It uses the middle total.")
        } else {
            Text("Until there are three fully tracked weeks, Gasta adds the typical amounts for the remaining weekdays.")
        }
        Caption("Days without a budget or recorded spending are skipped. Incomplete records can affect estimates.")
        if (week == null || month == null) {
            Caption("A longer estimate needs at least three recent examples of each remaining weekday.")
        }
        Heading("Typical daily spending")
        for (weekday in DayOfWeek.entries) outlook.typical[weekday]?.let { Line(weekday.label, money(it)) }
        Primary("Done") { details = false }
    }
}

@Composable
private fun RowScope.Projection(label: String, cents: Long) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(money(cents), style = MaterialTheme.typography.titleMedium, maxLines = 1,
            autoSize = TextAutoSize.StepBased(12.sp, 17.sp, 1.sp))
    }
}
