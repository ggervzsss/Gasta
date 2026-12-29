package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.ggervzsss.gasta.app.R
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun Int.twoDigits() = toString().padStart(2, '0')
private val twelveHour = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

@Composable
internal fun ClockField(label: String, value: String, format12: Boolean = false, change: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val time = LocalTime.parse(value)
    Choice(label, if (format12) time.format(twelveHour) else value) { open = true }
    if (open) ClockPicker(time, { open = false }) {
        change(it.hour.twoDigits() + ":" + it.minute.twoDigits())
        open = false
    }
}

@Composable
internal fun ClockPicker(initial: LocalTime, cancel: () -> Unit, apply: (LocalTime) -> Unit) {
    var hour by rememberSaveable { mutableStateOf(((initial.hour + 11) % 12 + 1).twoDigits()) }
    var minute by rememberSaveable { mutableStateOf(initial.minute.twoDigits()) }
    var pm by rememberSaveable { mutableStateOf(initial.hour >= 12) }
    var minutes by rememberSaveable { mutableStateOf(false) }
    val h = hour.toIntOrNull()?.takeIf { it in 1..12 }
    val m = minute.toIntOrNull()?.takeIf { it in 0..59 }
    val time = LocalTime.of((h ?: 12) % 12 + if (pm) 12 else 0, m ?: 0)
    val valid = h != null && m != null
    Dialog(onDismissRequest = cancel) {
        val focus = LocalFocusManager.current
        val colors = MaterialTheme.colorScheme
        fun adjust(byMinute: Boolean, delta: Int) {
            focus.clearFocus()
            minutes = byMinute
            val next = time.plusMinutes(delta * if (byMinute) 1L else 60L)
            if (byMinute) minute = next.minute.twoDigits()
            if (!byMinute || h != null) {
                hour = ((next.hour + 11) % 12 + 1).twoDigits()
                pm = next.hour >= 12
            }
        }
        Surface(shape = MaterialTheme.shapes.extraLarge, color = colors.surfaceContainerLowest) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Choose time", Modifier.fillMaxWidth().semantics { heading() },
                        style = MaterialTheme.typography.titleLarge)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClockNumber("Hour", hour, !minutes, h == null, { minutes = false },
                            { hour = it }, { adjust(false, it) })
                        Text(":", style = MaterialTheme.typography.headlineMedium)
                        ClockNumber("Minute", minute, minutes, m == null, { minutes = true },
                            { minute = it }, { adjust(true, it) })
                        Column(Modifier.weight(.9f).selectableGroup()) {
                            listOf("AM", "PM").forEachIndexed { index, label ->
                                val active = pm == (index == 1)
                                Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(MaterialTheme.shapes.small)
                                    .background(if (active) colors.primary else colors.surfaceContainerLowest)
                                    .selectable(active, role = Role.RadioButton) { pm = index == 1 },
                                    contentAlignment = Alignment.Center) {
                                    Text(label, color = if (active) colors.onPrimary else colors.primary,
                                        style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    }
                    Text(when {
                        h == null -> "Enter an hour from 1 to 12"
                        m == null -> "Enter minutes from 00 to 59"
                        minutes -> "Choose minutes"
                        else -> "Choose an hour"
                    }, Modifier.padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center, minLines = 2)
                    ClockFace(minutes, if (minutes) m else h, {
                        focus.clearFocus()
                        if (minutes) minute = it.twoDigits() else hour = it.twoDigits()
                    }, { minutes = true })
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(cancel) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button({ apply(time) }, enabled = valid, shape = GastaSize.actionShape) { Text("Use time") }
                }
            }
        }
    }
}

@Composable
private fun RowScope.ClockNumber(
    label: String, value: String, active: Boolean, invalid: Boolean, activate: () -> Unit,
    change: (String) -> Unit, step: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val focus = LocalFocusManager.current
    var selection by remember { mutableStateOf(TextRange(value.length)) }
    @Composable fun Arrow(up: Boolean) {
        IconButton({ step(if (up) 1 else -1) }, Modifier.size(48.dp)) {
            Icon(painterResource(R.drawable.ic_chevron),
                (if (up) "Increase " else "Decrease ") + label.lowercase(),
                Modifier.size(20.dp).rotate(if (up) -90f else 90f), tint = colors.primary)
        }
    }
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Arrow(true)
        BasicTextField(
            value = TextFieldValue(value, selection),
            onValueChange = {
                if (it.text.all { digit -> digit in '0'..'9' }) {
                    if (it.text.length <= 2) {
                        selection = it.selection
                        change(it.text)
                    } else if (value.length == 2 && it.text.length == 3 && it.selection.end > 0) {
                        // Some keyboards collapse the initial selection on the first tap.
                        selection = TextRange(1)
                        change(it.text[it.selection.end - 1].toString())
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().onFocusChanged {
                if (it.isFocused) {
                    activate()
                    selection = TextRange(0, value.length)
                }
            }.semantics {
                contentDescription = label
                if (invalid) error(if (label == "Hour") "Use 1 to 12" else "Use 00 to 59")
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineMedium.copy(textAlign = TextAlign.Center,
                color = if (active) colors.primary else colors.onSurface, fontFeatureSettings = "tnum"),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number,
                imeAction = if (label == "Hour") ImeAction.Next else ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            decorationBox = { input ->
                Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).background(LocalGastaColors.current.field, shape)
                    .border(if (active) 2.dp else 1.dp, if (active) colors.primary else LocalGastaColors.current.fieldEdge,
                        shape), contentAlignment = Alignment.Center) { input() }
            },
        )
        Arrow(false)
    }
}
