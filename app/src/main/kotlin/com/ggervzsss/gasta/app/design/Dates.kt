package com.ggervzsss.gasta.app.design

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.Choice
import java.time.Clock
import java.time.format.DateTimeFormatter
import java.time.LocalDate

@Composable
internal fun PaymentTime(label: String, at: Long?, clock: Clock, onChange: (Long) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Choice(label, timeLabel(at)) { choosing = true }
    if (choosing) {
        val now = clock.millis()
        TimePanel(at ?: now, now, { choosing = false }, label) { onChange(it); choosing = false }
    }
}

internal fun String.calendarDay() = runCatching { LocalDate.parse(this) }.getOrNull()?.takeIf { it.year in 1..9999 }

internal val shortDate = DateTimeFormatter.ofPattern("MMM d")
internal val fullDate = DateTimeFormatter.ofPattern("MMM d, uuuu")

internal fun String.displayDate() = LocalDate.parse(this).format(fullDate)
