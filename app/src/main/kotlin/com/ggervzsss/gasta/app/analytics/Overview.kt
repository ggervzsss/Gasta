package com.ggervzsss.gasta.app.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ggervzsss.gasta.app.settings.LocalPreferences
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun Summary.Overview(home: Dashboard, insights: () -> Unit, navigate: (ReportTab) -> Unit) {
    val colors = LocalGastaColors.current
    val large = LocalDensity.current.fontScale > 1.2f
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
        .glassPanel(colors.dark, GastaSize.cardRadius).padding(16.dp)) {
        Row(Modifier.fillMaxWidth().clickable { navigate(ReportTab.Spending) },
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("My spending", style = MaterialTheme.typography.titleSmall)
                    Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary)
                }
                Text(display(report.net), style = MaterialTheme.typography.headlineMedium,
                    autoSize = TextAutoSize.StepBased(18.sp, 31.sp, 1.sp),
                    color = if (report.net < 0) colors.debit else colors.amount)
                Text(period.range(), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!large) Illustration(R.drawable.art_menu_analytics, size = 66.dp)
        }
        Trend(flow = false, compact = true)
    }
    val incoming = display(report.inflow, true)
    val outgoing = display(-report.outflow)
    @Composable fun Stat(moneyIn: Boolean, modifier: Modifier) {
        val title = if (moneyIn) "Money in" else "Money out"
        val tint = if (moneyIn) MaterialTheme.colorScheme.tertiary else colors.debit
        Column(modifier.clickable { show(title, if (moneyIn) ReportLine.In else ReportLine.Out) }
            .padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(painterResource(R.drawable.ic_down), null, Modifier.size(17.dp).rotate(if (moneyIn) 45f else 225f),
                    tint = tint)
                Text(title, style = MaterialTheme.typography.titleSmall)
            }
            Text(if (moneyIn) incoming else outgoing, style = MaterialTheme.typography.titleLarge,
                autoSize = TextAutoSize.StepBased(14.sp, 20.sp, 1.sp), color = tint)
        }
    }
    if (large || maxOf(incoming.length, outgoing.length) > 12) {
        Stat(true, Modifier.fillMaxWidth())
        Stat(false, Modifier.fillMaxWidth())
    } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stat(true, Modifier.weight(1f))
        VerticalDivider(Modifier.height(44.dp), color = colors.hairline)
        Stat(false, Modifier.weight(1f))
    }
    Rule()
    Row(Modifier.fillMaxWidth().heightIn(min = GastaSize.touch).clickable { navigate(ReportTab.CashFlow) },
        verticalAlignment = Alignment.CenterVertically) {
        val net = display(report.cashFlow, true)
        val tint = when {
            report.cashFlow < 0 -> colors.debit
            report.cashFlow > 0 -> MaterialTheme.colorScheme.tertiary
            else -> Color.Unspecified
        }
        if (large || net.length > 15) Box(Modifier.weight(1f)) { Line("Net cash flow", net) }
        else {
            Text("Net cash flow", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(net, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = tint)
        }
        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Rule()
    val settings = LocalPreferences.current
    val caption = when {
        settings.spendingPatterns && settings.spendingEstimates -> "Estimates, patterns and suggestions"
        settings.spendingEstimates -> "Daily, weekly and monthly estimates"
        settings.spendingPatterns -> "Spending patterns"
        else -> "Manage spending insights"
    }
    ActionRow(R.drawable.art_spending_insights, "Spending insights", caption, onClick = insights)
    Rule()
    Heading("Where my money went", "View all") { navigate(ReportTab.Spending) }
    Categories(home.position.catalog, compact = true)
}

/** Match the Summary hero and cash-flow columns without suggesting fake chart values. */
@Composable
internal fun LoadingOverview() {
    LoadingPlaceholder("Preparing Analytics") {
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        val shape = MaterialTheme.shapes
        Spacer(Modifier.fillMaxWidth().height(204.dp).background(color, shape.extraLarge))
        Row(Modifier.padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            repeat(2) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Spacer(Modifier.fillMaxWidth(.52f).height(13.dp).background(color, shape.small))
                    Spacer(Modifier.fillMaxWidth(.85f).height(22.dp).background(color, shape.small))
                }
            }
        }
    }
}
