package com.ggervzsss.gasta.app.analytics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.history.monthTitle
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal fun Period.range(): String {
    val start = LocalDate.parse(from)
    val end = LocalDate.parse(through)
    return when {
        start == end -> start.format(fullDate)
        start.year != end.year -> start.format(fullDate) + " – " + end.format(fullDate)
        start.month == end.month -> start.format(shortDate) + "–" + end.dayOfMonth + ", " + end.year
        else -> start.format(shortDate) + " – " + end.format(fullDate)
    }
}

internal fun ReportUnit.label(date: LocalDate, today: LocalDate) = when (this) {
    ReportUnit.Day -> date.format(fullDate)
    ReportUnit.Week -> period(date, today).range()
    ReportUnit.Month -> date.format(monthTitle)
    ReportUnit.Year -> date.year.toString()
}

@Composable
internal fun PeriodBar(
    unit: ReportUnit, date: LocalDate, today: LocalDate, choose: () -> Unit, move: (LocalDate) -> Unit,
    switch: ((ReportUnit, LocalDate) -> Unit)?,
) {
    val current = unit.first(date) == unit.first(today)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable(onClick = choose),
            verticalAlignment = Alignment.CenterVertically) {
            Text(unit.label(date, today), Modifier.weight(1f, false), style = MaterialTheme.typography.titleMedium)
            Icon(painterResource(R.drawable.ic_chevron), "Choose period", Modifier.size(18.dp).rotate(90f),
                tint = MaterialTheme.colorScheme.primary)
        }
        if (switch != null && (unit == ReportUnit.Month || unit == ReportUnit.Year)) {
            Box(Modifier.fillMaxWidth(.45f).padding(vertical = 4.dp)) {
                OptionStrip(listOf("Month", "Year"), if (unit == ReportUnit.Year) 1 else 0) {
                    val next = if (it == 0) ReportUnit.Month else ReportUnit.Year
                    if (next != unit) switch(next, date)
                }
            }
        } else {
            if (!current) TextButton({ move(today) }) { Text("Current") }
            Arrows(unit.move(date, -1).year > 0, !current) { move(unit.move(date, it)) }
        }
    }
}

@Composable
private fun Arrows(earlier: Boolean, later: Boolean, move: (Long) -> Unit) {
    IconButton({ move(-1) }, enabled = earlier) {
        Icon(painterResource(R.drawable.ic_chevron), "Previous period", Modifier.size(18.dp).rotate(180f))
    }
    IconButton({ move(1) }, enabled = later) {
        Icon(painterResource(R.drawable.ic_chevron), "Next period", Modifier.size(18.dp))
    }
}

@Composable
internal fun PeriodChooser(
    unit: ReportUnit, date: LocalDate, today: LocalDate, close: () -> Unit, confirm: (ReportUnit, LocalDate) -> Unit,
) {
    var selected by rememberSaveable { mutableStateOf(unit) }
    var raw by rememberSaveable { mutableStateOf(date.toString()) }
    val target = LocalDate.parse(raw)
    val yearly = selected == ReportUnit.Year
    val first = if (yearly) target.withDayOfYear(1).minusYears(((target.year - 1) % 12).toLong())
        else target.withDayOfMonth(1)
    Panel("Choose period", close) {
        OptionStrip(ReportUnit.entries.map { it.name }, selected.ordinal) { selected = ReportUnit.entries[it] }
        val field = selected == ReportUnit.Day || selected == ReportUnit.Week
        val step = if (yearly) 12L else 1L
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(when {
                yearly -> "${first.year}–${first.year + 11}"
                field -> first.format(monthTitle)
                else -> first.year.toString()
            }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Arrows(if (field) first.year > 1 || first.monthValue > 1 else first.year > step,
                if (field) first.plusMonths(1) <= today else first.year + step <= today.year) { sign ->
                raw = minOf(today, if (field) target.plusMonths(sign) else target.plusYears(sign * step)).toString()
            }
        }
        if (field) {
            val offset = first.dayOfWeek.value % 7
            Row {
                listOf("Su","Mo","Tu","We","Th","Fr","Sa").forEach {
                    Text(it, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                }
            }
            repeat((first.lengthOfMonth() + offset + 6) / 7) { week ->
                Row {
                    repeat(7) { d ->
                        val n = week * 7 + d - offset + 1
                        if (n !in 1..first.lengthOfMonth()) Spacer(Modifier.weight(1f))
                        else {
                            val candidate = first.withDayOfMonth(n)
                            CalendarOption(Modifier.weight(1f), n.toString(), candidate <= today,
                                selected.first(target) == selected.first(candidate)) { raw = candidate.toString() }
                        }
                    }
                }
            }
        } else repeat(4) { i ->
            Row {
                repeat(3) { j ->
                    val n = (i * 3 + j).toLong()
                    val candidate = if (yearly) first.plusYears(n) else first.withDayOfYear(1).plusMonths(n)
                    CalendarOption(Modifier.weight(1f),
                        if (yearly) candidate.year.toString() else candidate.format(DateTimeFormatter.ofPattern("MMM")),
                        candidate <= today, selected.first(target) == candidate) { raw = candidate.toString() }
                }
            }
        }
        Text(selected.label(target, today), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Primary("Show " + selected.name.lowercase()) { confirm(selected, target) }
        TextButton({ confirm(selected, today) }, Modifier.fillMaxWidth()) {
            Text(if (selected == ReportUnit.Day) "Today" else "This " + selected.name.lowercase())
        }
    }
}

@Composable
private fun CalendarOption(modifier: Modifier, label: String, enabled: Boolean, selected: Boolean, change: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(selected, change, modifier, enabled, MaterialTheme.shapes.medium,
        color = if (selected) colors.surfaceContainer else androidx.compose.ui.graphics.Color.Transparent) {
        Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
            Text(label, color = when {
                !enabled -> colors.onSurfaceVariant.copy(alpha = .45f)
                selected -> colors.primary
                else -> colors.onSurface
            }, style = MaterialTheme.typography.labelLarge)
        }
    }
}
