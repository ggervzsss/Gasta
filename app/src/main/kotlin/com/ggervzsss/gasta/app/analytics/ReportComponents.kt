package com.ggervzsss.gasta.app.analytics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun Heading(title: String, link: String? = null, open: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = GastaSize.touch), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        if (link != null) TextButton(open) { Text(link) }
    }
}

@Composable
internal fun ReportHero(label: String, value: String, caption: String, open: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = open).padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label(label)
        Text(value, style = MaterialTheme.typography.headlineMedium,
            color = if (value.startsWith("−")) LocalGastaColors.current.debit else LocalGastaColors.current.amount)
        if (caption.isNotEmpty()) Text(caption, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Label(label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f, false), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun PairOfStats(
    first: String, left: String, second: String, right: String, onFirst: () -> Unit, onSecond: () -> Unit,
) {
    @Composable fun Stat(label: String, value: String, modifier: Modifier, show: () -> Unit) {
        Column(modifier.clickable(onClick = show).padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Label(label)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold,
                color = if (value.startsWith("−")) LocalGastaColors.current.debit else MaterialTheme.colorScheme.onSurface)
        }
    }
    Rule()
    if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f || maxOf(left.length, right.length) > 12) {
        Stat(first, left, Modifier.fillMaxWidth(), onFirst)
        Stat(second, right, Modifier.fillMaxWidth(), onSecond)
    } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stat(first, left, Modifier.weight(1f), onFirst)
        VerticalDivider(Modifier.height(44.dp), color = LocalGastaColors.current.hairline)
        Stat(second, right, Modifier.weight(1f), onSecond)
    }
    Rule()
}

@Composable
internal fun Rule() = HorizontalDivider(color = LocalGastaColors.current.hairline)

@Composable
internal fun ReportRow(label: String, value: String, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = GastaSize.touch).clickable(onClick = open)
        .padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { Line(label, value) }
        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
    }
    Rule()
}

internal enum class ReportPanel { Period, Spending, Average, Loans, About }

internal data class Summary(
    val report: Report, private val comparison: Report?, val period: Period, val unit: ReportUnit,
    val open: (Selection) -> Unit, val panel: (ReportPanel) -> Unit,
    val zoom: (ReportUnit, String) -> Unit,
) {
    // The People glossary uses only this period. Comparison tabs wait for both.
    val previous: Report get() = requireNotNull(comparison)
    fun display(cents: Long, signed: Boolean = false) =
        (if (signed && cents > 0L) "+" else "") + money(cents)
    fun show(title: String, line: ReportLine, range: Period = period) = open(Selection(title, range, line))
    @Composable fun ReportItem(title: String, amount: Long, line: ReportLine, signed: Boolean = false) {
        ReportRow(title, display(amount, signed)) { show(title, line) }
    }
}
