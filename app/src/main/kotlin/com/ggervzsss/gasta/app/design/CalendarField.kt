package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.ggervzsss.gasta.app.R
import java.time.LocalDate

/** Keep the text path for direct entry and dates outside the picker range.
 * Material dates represent midnight UTC. Converting via epoch day avoids a device zone shift. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarField(label: String, value: String, change: (String) -> Unit, problem: String? = null) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val caption = label.substringBefore(" ·").substringBefore(" (")
    GastaField(label, value, change, problem = problem, trailing = {
        IconButton({ choosing = true }) {
            Icon(painterResource(R.drawable.ic_calendar), "Choose date for $caption",
                Modifier.size(GastaSize.toolbarIcon), tint = MaterialTheme.colorScheme.primary)
        }
    })
    if (choosing) {
        val initial = value.calendarDay()?.takeIf { it.year in DatePickerDefaults.YearRange }
        val picker = rememberDatePickerState(initialSelectedDateMillis = initial?.toEpochDay()?.times(86_400_000L))
        val selected = picker.selectedDateMillis?.let { LocalDate.ofEpochDay(Math.floorDiv(it, 86_400_000L)) }
        DatePickerDialog(onDismissRequest = { choosing = false }, confirmButton = {
            TextButton({
                if (selected != null) change(selected.toString())
                choosing = false
            }, enabled = selected != null) { Text("Use date") }
        }, dismissButton = {
            TextButton({ choosing = false }) { Text("Cancel") }
        }) {
            DatePicker(picker, modifier = Modifier.verticalScroll(rememberScrollState()),
                title = { Text(caption, Modifier.padding(start = 24.dp, top = 16.dp),
                    style = MaterialTheme.typography.titleMedium) })
        }
    }
}
