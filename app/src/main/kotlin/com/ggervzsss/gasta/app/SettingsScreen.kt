package com.ggervzsss.gasta.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(style: Appearance, model: GastaModel, back: () -> Unit, presets: () -> Unit, recovery: () -> Unit, reminders: () -> Unit) {
    Page("Settings", back) {
        Text("Appearance", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("System","Light","Dark").forEach { mode ->
                FilterChip(style.mode == mode, { model.preferences(style.copy(mode = mode)) }, { Text(mode) })
            }
        }
        var schedule by rememberSaveable { mutableStateOf(false) }
        Choice("Scheduled dark mode", style.darkStart + " – " + style.darkEnd, style.mode == "Schedule") { schedule = true }
        if (schedule) Panel("Dark mode schedule", { schedule = false }) {
            var from by rememberSaveable { mutableStateOf(style.darkStart) }
            var until by rememberSaveable { mutableStateOf(style.darkEnd) }
            Text("Use local time in 24-hour format.")
            Input("Dark from",from,{ from = it })
            Input("Light from",until,{ until = it })
            val valid = from != until && listOf(from,until).all { it.length == 5 && runCatching { java.time.LocalTime.parse(it) }.isSuccess }
            Primary("Apply schedule",valid) {
                model.preferences(style.copy(mode = "Schedule", darkStart = from, darkEnd = until))
                schedule = false
            }
        }
        Choice("Plus Jakarta Sans", selected = !style.systemFont) { model.preferences(style.copy(systemFont = false)) }
        Choice("System font", selected = style.systemFont) { model.preferences(style.copy(systemFont = true)) }
        Choice("Haptic feedback", "After a successful save", style.haptic) { model.preferences(style.copy(haptic = !style.haptic)) }
        Choice("Hide amounts", selected = style.masked) { model.preferences(style.copy(masked = !style.masked)) }
        Choice("Reminders", "Bills, loans, check-ins and insights", onClick = reminders)
        Choice("Presets and categories", onClick = presets)
        Choice("Backup & recovery", "Encrypted, portable copies", onClick = recovery)
    }
}
