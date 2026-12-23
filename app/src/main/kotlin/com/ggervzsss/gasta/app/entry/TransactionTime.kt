package com.ggervzsss.gasta.app.entry

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.ggervzsss.gasta.app.design.CalendarField
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.Line
import com.ggervzsss.gasta.app.Panel
import com.ggervzsss.gasta.app.Primary
import com.ggervzsss.gasta.app.design.GastaField
import com.ggervzsss.gasta.app.design.OptionStrip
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

private val caption = DateTimeFormatter.ofPattern("EEEE, MMM d, uuuu", Locale.ENGLISH)

@Composable
fun TimePanel(
    at: Long, now: Long, dismiss: () -> Unit,
    title: String = "Expense time", requiredDay: String? = null, save: (Long) -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val initial = Instant.ofEpochMilli(at).atZone(zone)
    var date by rememberSaveable { mutableStateOf(initial.toLocalDate().toString()) }
    var hour by rememberSaveable { mutableStateOf(((initial.hour + 11) % 12 + 1).toString()) }
    var minute by rememberSaveable { mutableStateOf(initial.minute.toString().padStart(2, '0')) }
    var pm by rememberSaveable { mutableStateOf(initial.hour >= 12) }
    var editDate by rememberSaveable { mutableStateOf(false) }
    val parsed = runCatching { transactionInstant(date, hour, minute, pm, zone, now) }
    val instant = parsed.getOrNull()
    val budget = instant?.let { budgetDay(it).toString() }
    val error = when {
        instant == null -> parsed.exceptionOrNull()?.message
        requiredDay != null && budget != requiredDay -> "Choose a time in budget day $requiredDay. Use History for earlier expenses."
        else -> null
    }
    Panel(title, dismiss) {
        if (editDate) CalendarField("Date (YYYY-MM-DD)", date, { date = it })
        else TextButton({ editDate = true }) { Text(initial.format(caption) + " · Change") }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f)) { GastaField("Hour", hour, { hour = it }, decimal = true) }
            Text(":", style = MaterialTheme.typography.titleLarge)
            Box(Modifier.weight(1f)) { GastaField("Minute", minute, { minute = it }, decimal = true) }
            Box(Modifier.weight(1.6f).align(Alignment.Bottom)) {
                OptionStrip(listOf("AM", "PM"), if (pm) 1 else 0) { pm = it == 1 }
            }
        }
        if (budget != null) Line("Budget day", budget)
        Text("Local time · ${zone.id}. Budget days start at 4 AM in Manila.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
        if (requiredDay == null || requiredDay == budgetDay(Instant.ofEpochMilli(now)).toString()) {
            TextButton({ save(now) }) { Text("Use current time") }
        }
        Primary("Set time", instant != null && error == null) { save(requireNotNull(instant).toEpochMilli()) }
    }
}
