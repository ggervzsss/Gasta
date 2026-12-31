package com.ggervzsss.gasta.app.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import java.time.YearMonth
import kotlin.math.abs

private data class Interval(val label: String, val tick: String, val period: Period, val totals: Totals)

private fun Report.samples(unit: ReportUnit, locale: java.util.Locale): List<Interval> {
    val labels = when (unit) {
        ReportUnit.Year -> DateTimeFormatter.ofPattern("MMMM", locale)
        ReportUnit.Week -> DateTimeFormatter.ofPattern("EEE", locale)
        else -> null
    }
    if (unit == ReportUnit.Year) return List(through.monthValue) { index ->
        val month = YearMonth.from(from).plusMonths(index.toLong())
        val label = month.format(requireNotNull(labels))
        Interval(label, label.take(1), Period(month.atDay(1).toString(), minOf(month.atEndOfMonth(), through).toString()),
            monthly[month] ?: Totals())
    }
    return List(dayCount(AverageBasis.Calendar).toInt()) { index ->
        val date = from.plusDays(index.toLong())
        val tick = if (unit == ReportUnit.Week) date.format(requireNotNull(labels)) else date.dayOfMonth.toString()
        Interval(date.format(shortDate), tick, Period(date.toString(), date.toString()), daily[date]?.totals ?: Totals())
    }
}

@Composable
internal fun Summary.Trend(flow: Boolean, compact: Boolean = false) {
    if (unit == ReportUnit.Day) return
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val bars = remember(report, unit, locale) { report.samples(unit, locale) }
    if (bars.isEmpty()) return
    val peak = bars.maxOf { if (flow) maxOf(it.totals.inflow, it.totals.outflow) else abs(it.totals.net) }
    if (peak == 0L) return
    val negative = !flow && bars.any { it.totals.net < 0 }
    val line = if (flow) ReportLine.Movements else ReportLine.Net
    val heading = (if (unit == ReportUnit.Year) "Monthly " else "Daily ") + if (flow) "cash flow" else "net spending"
    var list by rememberSaveable { mutableStateOf(false) }
    val grid = LocalGastaColors.current.hairline
    val debit = LocalGastaColors.current.debit
    val blue = MaterialTheme.colorScheme.primary
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    fun choose(index: Int) {
        if (compact && unit == ReportUnit.Year) zoom(ReportUnit.Month, bars[index].period.from)
        else selected = index
    }
    val bar = bars.getOrNull(selected)
    val close = { selected = -1; list = false }
    val step = if (bar != null) {
        val month = unit == ReportUnit.Year
        PanelStep(if (month) bar.label + " " + report.from.year else "Daily breakdown",
            back = if (list) ({ selected = -1 }) else null, details = true, scrollKey = selected) {
            val finish = sheetFinish()
            val totals = bar.totals
            if (flow) {
                CenterTotal(bar.period.range(), display(totals.inflow - totals.outflow, true), "Net cash flow")
                Line("Money in", display(totals.inflow))
                Line("Money out", display(-totals.outflow))
            } else {
                CenterTotal(bar.period.range(), display(totals.net), "My spending")
                Line("My purchases", display(totals.spending))
                if (totals.refund != 0L) Line("Prior credits", display(-totals.refund))
            }
            Primary(if (month) "Open month" else "Open daily analytics") {
                finish {
                    close()
                    zoom(if (month) ReportUnit.Month else ReportUnit.Day, bar.period.from)
                }
            }
            TextButton({
                finish {
                    close()
                    show(bar.label, line, bar.period)
                }
            }, Modifier.fillMaxWidth()) { Text("View entries") }
        }
    } else if (list) PanelStep(heading, scrollKey = -1) {
        bars.forEachIndexed { i, row ->
            val values = with(row.totals) { if (flow) money(inflow) + " in · " + money(outflow) + " out" else money(net) }
            Choice(row.label, values) { selected = i }
        }
    } else null
    step?.Show(close)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!compact) Column(Modifier.height(120.dp).widthIn(max = 88.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(money(peak).removeSuffix(".00"), style = MaterialTheme.typography.labelSmall)
            Text(if (negative) money(-peak).removeSuffix(".00") else "0", style = MaterialTheme.typography.labelSmall)
        }
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(if (compact) 78.dp else 120.dp).semantics {
                contentDescription = heading
                onClick("View exact amounts") { list = true; true }
            }.pointerInput(bars, unit, compact) {
                detectTapGestures { pos -> choose((pos.x * bars.size / size.width).toInt().coerceIn(bars.indices)) }
            }) {
                val step = size.width / bars.size
                val baseline = if (negative) size.height / 2f else size.height
                for (y in listOf(0f, size.height / 2f, size.height))
                    drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                bars.forEachIndexed { i, bar ->
                    val width = (step * (if (flow) .35f else .68f)).coerceAtMost(24.dp.toPx())
                    val center = step * (i + .5f)
                    fun paint(cents: Long, x: Float, red: Boolean) {
                        if (cents == 0L) return
                        // Ratios are used only for pixels. Labels and details use exact ledger values.
                        val h = (baseline * (abs(cents).toDouble() / peak).toFloat()).coerceAtLeast(2.dp.toPx())
                        val tint = when {
                            red -> debit
                            compact && cents < peak -> blue.copy(alpha = .48f)
                            else -> blue
                        }
                        drawRoundRect(tint, Offset(x, if (cents < 0) baseline else baseline - h),
                            Size(width, h), CornerRadius(3.dp.toPx()))
                    }
                    if (flow) {
                        paint(bar.totals.inflow, center - width, false)
                        paint(bar.totals.outflow, center + 1f, true)
                    } else paint(bar.totals.net, center - width / 2f, bar.totals.net < 0)
                }
            }
            val yearly = unit == ReportUnit.Year
            val stride = when {
                yearly && !compact -> 1
                yearly && bars.size > 6 -> 2
                else -> (bars.size + 6) / 7
            }
            Row(Modifier.fillMaxWidth()) {
                bars.forEachIndexed { index, interval ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if ((bars.lastIndex - index) % stride == 0) {
                            val tick = if (compact && yearly) interval.label.take(3) else interval.tick
                            Text(tick, Modifier.wrapContentWidth(unbounded = true), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
    if (flow) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally)) {
        Text("● Money in", color = blue, style = MaterialTheme.typography.bodySmall)
        Text("● Money out", color = debit, style = MaterialTheme.typography.bodySmall)
    }
    if (!compact) TextButton({ list = true }, Modifier.fillMaxWidth()) { Text("View exact amounts") }
}
