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
        Caption(if (outlook.remainingToday == null)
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
        Text("Gasta looks at what you spent after this time on ${outlook.matchingDays} tracked ${day}s in the last eight weeks. The middle amount is the estimate for the rest of today, until 4 AM in Manila.")
        Text("For later days, Gasta adds the typical spending for each weekday. Days without a budget or recorded spending are skipped. Incomplete records can affect the estimates.")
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
