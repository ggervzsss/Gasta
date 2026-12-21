package com.ggervzsss.gasta.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.ledger.Period
import com.ggervzsss.gasta.ledger.Report
import com.ggervzsss.gasta.ledger.money
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private data class Interval(val label: String, val cents: Long, val period: Period)

/** Keep empty dates on the axis. The expandable list offers the exact amounts and accessible navigation. */
@Composable
internal fun SpendingTrend(report: Report, yearly: Boolean, open: (String, Period) -> Unit) {
    var expanded by rememberSaveable(report.from,yearly) { mutableStateOf(false) }
    val samples = remember(report,yearly) {
        if (yearly) List(12) { index ->
            val month = YearMonth.from(report.from).plusMonths(index.toLong())
            Interval(month.format(DateTimeFormatter.ofPattern("MMMM")),
                report.monthly[month]?.spending ?: 0,Period(month.atDay(1).toString(),month.atEndOfMonth().toString()))
        } else List(report.from.lengthOfMonth()) { index ->
            val day = report.from.plusDays(index.toLong())
            Interval(day.format(DateTimeFormatter.ofPattern("EEE, MMM d")),
                report.daily[day]?.spending ?: 0,Period(day.toString(),day.toString()))
        }
    }
    val highest = samples.maxBy { it.cents }
    val title = if (yearly) "Spending by month" else "Spending by day"
    val colors = MaterialTheme.colorScheme
    if (highest.cents == 0L) return
    Surface(color = colors.surfaceContainer,shape = MaterialTheme.shapes.large) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp,vertical = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().height(92.dp).semantics {
                contentDescription = "Highest spending · " + highest.label + " · " + money(highest.cents)
            }, horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                samples.forEach { item ->
                    // Convert the exact ratio to a visual height only. Displayed amounts always use integer centavos.
                    val units = (item.cents.toBigInteger() * 92.toBigInteger() / highest.cents.toBigInteger()).toInt()
                    val color = when {
                        item.cents == 0L -> colors.outlineVariant
                        item.cents == highest.cents -> colors.primary
                        else -> colors.primaryContainer
                    }
                    Box(Modifier.weight(1f).height(units.coerceAtLeast(if (item.cents == 0L) 1 else 4).dp)
                        .background(color,MaterialTheme.shapes.small))
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(samples.first().label,style = MaterialTheme.typography.labelSmall)
                Text(samples.last().label,style = MaterialTheme.typography.labelSmall)
            }
            TextButton({ expanded = !expanded }) {
                Text(if (expanded) "Hide breakdown" else "View exact amounts")
            }
        }
    }
    if (expanded) samples.filter { it.cents > 0 }.forEach { item ->
        Choice(item.label,money(item.cents)) { open(item.label,item.period) }
    }
}
