package com.ggervzsss.gasta.app.design

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.Choice
import com.ggervzsss.gasta.app.GastaModel
import java.time.format.DateTimeFormatter
import com.ggervzsss.gasta.app.entry.TimePanel
import com.ggervzsss.gasta.app.presets.timeLabel
import java.time.LocalDate

@Composable
internal fun PaymentTime(label: String, at: Long?, model: GastaModel, onChange: (Long) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    Choice(label, timeLabel(at)) { choosing = true }
    if (choosing) {
        val now = model.clock.millis()
        TimePanel(at ?: now, now, { choosing = false }, label) { onChange(it); choosing = false }
    }
}

internal fun String.calendarDay() = runCatching { LocalDate.parse(this) }.getOrNull()?.takeIf { it.year in 1..9999 }

internal val shortDate = DateTimeFormatter.ofPattern("MMM d")
internal val fullDate = DateTimeFormatter.ofPattern("MMM d, uuuu")

internal fun String.displayDate() = LocalDate.parse(this).format(fullDate)
