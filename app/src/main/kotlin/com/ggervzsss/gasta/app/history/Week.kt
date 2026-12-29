package com.ggervzsss.gasta.app.history

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.GastaSize
import com.ggervzsss.gasta.app.design.LocalGastaColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val monthTitle = DateTimeFormatter.ofPattern("MMMM uuuu", Locale.ENGLISH)
private val spoken = DateTimeFormatter.ofPattern("EEEE, MMMM d, uuuu", Locale.ENGLISH)
private val compact = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)
private val dateTitle = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)

internal fun LocalDate.sunday(): LocalDate = minusDays((dayOfWeek.value % 7).toLong())

internal fun LocalDate.caption(today: LocalDate): String {
    val label = when (this) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH)
    }
    return "$label · ${format(dateTitle)}" + if (year != today.year) ", $year" else ""
}

@Composable
internal fun Week(
    day: LocalDate, today: LocalDate, marked: Set<LocalDate>, requested: LocalDate,
    month: () -> Unit, change: (LocalDate) -> Unit,
) {
    val start = day.sunday()
    val colors = MaterialTheme.colorScheme
    // Repeated arrows advance from the last request even while its read is pending.
    val earlier = requested.minusWeeks(1)
    val later = minOf(today, requested.plusWeeks(1))
    val canGoBack = earlier.year > 0
    val canGoForward = requested.sunday() != today.sunday()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextButton(month, Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) {
            Text(day.format(monthTitle), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(15.dp).rotate(90f))
            Spacer(Modifier.weight(1f))
        }
        if (day != today) TextButton({ change(today) }) { Text("Today") }
        IconButton({ change(earlier) }, enabled = canGoBack) {
            Icon(painterResource(R.drawable.ic_chevron), "Previous week", Modifier.size(GastaSize.inlineIcon).rotate(180f))
        }
        IconButton({ change(later) }, enabled = canGoForward) {
            Icon(painterResource(R.drawable.ic_chevron), "Next week", Modifier.size(GastaSize.inlineIcon))
        }
    }
    Row(Modifier.fillMaxWidth().pointerInput(requested, today) {
        var moved = 0f
        detectHorizontalDragGestures(
            onDragStart = { moved = 0f },
            onDragEnd = {
                if (moved >= 48.dp.toPx() && canGoBack) change(earlier)
                if (moved <= -48.dp.toPx() && canGoForward) change(later)
            },
        ) { _, dx -> moved += dx }
    }) {
        repeat(7) { index ->
            val date = start.plusDays(index.toLong())
            DateButton(date, today, day, date in marked, Modifier.weight(1f), true) { change(date) }
        }
    }
}

@Composable
internal fun DateButton(
    date: LocalDate, today: LocalDate, day: LocalDate, marked: Boolean,
    modifier: Modifier, weekday: Boolean, click: () -> Unit,
) {
    val picked = date == day
    val colors = MaterialTheme.colorScheme
    val ink = if (date <= today) colors.onSurface else colors.outline
    val description = date.format(spoken) + if (marked) ", activity recorded" else ""
    Column(modifier.heightIn(min = GastaSize.touch)
        .selectable(picked, enabled = date <= today && date.year > 0, role = Role.Button, onClick = click)
        .semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        if (weekday) Text(date.format(compact), style = MaterialTheme.typography.bodySmall, color = ink)
        Box(Modifier.defaultMinSize(34.dp, 34.dp)
            .background(if (picked) LocalGastaColors.current.button else androidx.compose.ui.graphics.Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center) {
            Text(date.dayOfMonth.toString(), color = if (picked) androidx.compose.ui.graphics.Color.White else ink,
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.size(5.dp).background(if (marked && !picked) colors.primary else androidx.compose.ui.graphics.Color.Transparent, CircleShape))
    }
}
