package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.ledger.budgetDay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Resolve a real local minute, rejecting daylight-saving gaps and future times. */
internal fun transactionInstant(
    date: String, hour: String, minute: String, pm: Boolean, zone: ZoneId, now: Long,
): Instant {
    val day = runCatching { LocalDate.parse(date) }.getOrNull()
    require(day != null && day.year in 1..9999) { "Enter a calendar date in YYYY-MM-DD format." }
    val h = hour.toIntOrNull()
    val m = minute.toIntOrNull()
    require(hour.length in 1..2 && hour.all(Char::isDigit) && h != null && h in 1..12) { "Use 1 to 12 for the hour." }
    require(minute.length in 1..2 && minute.all(Char::isDigit) && m != null && m in 0..59) { "Use 00 to 59 for minutes." }
    val local = day.atTime(h % 12 + if (pm) 12 else 0, m)
    val time = local.atZone(zone)
    require(time.toLocalDateTime() == local) { "That time was skipped by a clock change." }
    val instant = time.toInstant()
    require(instant.toEpochMilli() <= now) { "Choose a time that has already passed." }
    return instant
}

@Composable
fun TimePanel(
    at: Long, now: Long, dismiss: () -> Unit,
    title: String = "Expense time", requiredDay: String? = null, save: (Long) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val initial = Instant.ofEpochMilli(rememberSaveable { at }).atZone(zone)
    val originalDate = initial.toLocalDate().toString()
    val originalTime = initial.toLocalTime().withSecond(0).withNano(0).toString()
    var date by rememberSaveable { mutableStateOf(originalDate) }
    var time by rememberSaveable { mutableStateOf(originalTime) }
    val hour = time.take(2).toInt()
    val parsed = runCatching {
        transactionInstant(date, ((hour + 11) % 12 + 1).toString(), time.takeLast(2), hour >= 12, zone, now)
    }
    val instant = parsed.getOrNull()
    val budget = instant?.let { budgetDay(it).toString() }
    val error = when {
        instant == null -> parsed.exceptionOrNull()?.message
        requiredDay != null && budget != requiredDay -> "Choose a time in budget day $requiredDay. Use History for earlier expenses."
        else -> null
    }
    val today = Instant.ofEpochMilli(now)
    val allowNow = requiredDay == null || requiredDay == budgetDay(today).toString()
    Panel(title, dismiss, action = if (!allowNow) null else ({
        val finish = sheetFinish()
        TextButton({ finish { save(now) } }, modifier = Modifier.semantics { contentDescription = "Use current time" }) {
            Text("Now")
        }
    })) {
        val finish = sheetFinish()
        ProtectSheetChanges(date != originalDate || time != originalTime)
        CalendarField("Date (YYYY-MM-DD)", date, { date = it })
        ClockField("Time", time, format12 = true) { time = it }
        Text(error ?: "Choose a date and time up to now.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = 2)
        Primary("Set time", instant != null && error == null) { finish { save(requireNotNull(instant).toEpochMilli()) } }
    }
}

private val timeFormat = DateTimeFormatter.ofPattern("MMM d · h:mm a", Locale.ENGLISH)
internal fun timeLabel(time: Long?): String =
    time?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(timeFormat) } ?: "Now"
