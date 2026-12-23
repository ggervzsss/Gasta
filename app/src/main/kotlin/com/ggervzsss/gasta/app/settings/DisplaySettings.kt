package com.ggervzsss.gasta.app.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.activity.HIDDEN
import java.time.LocalTime

private enum class DisplaySheet(val title: String) {
    Schedule("Schedule dark mode"), Font("Font"), Size("Text size")
}

@Composable
internal fun DisplaySettings(style: Appearance, back: () -> Unit, update: (Appearance) -> Unit) {
    var sheet by rememberSaveable { mutableStateOf<DisplaySheet?>(null) }
    val close = { sheet = null }
    Page("Appearance", back, gap = 7.dp) {
        SettingsHeading("Theme")
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("System", "Light", "Dark").forEach { option ->
                ThemeOption(option, style.mode == option, Modifier.weight(1f)) { update(style.copy(mode = option)) }
            }
        }
        Choice(DisplaySheet.Schedule.title, if (style.mode == "Schedule") style.darkStart + " – " + style.darkEnd else "Off",
            leading = { PreferenceIcon(R.drawable.ic_moon) }) {
            sheet = DisplaySheet.Schedule
        }
        DividerLine()
        ToggleRow("Two-finger swipe", style.swipe, "Swipe down to switch themes",
            leading = { PreferenceIcon(R.drawable.ic_down) }) { update(style.copy(swipe = it)) }
        SettingsHeading("Text")
        Choice(DisplaySheet.Font.title, if (style.systemFont) "Device font" else "Plus Jakarta Sans", leading = {
            Text("Aa", Modifier.clearAndSetSemantics {}, color = MaterialTheme.colorScheme.primary)
        }) { sheet = DisplaySheet.Font }
        DividerLine()
        Choice(DisplaySheet.Size.title, style.textSize.name, leading = { PreferenceIcon(R.drawable.ic_settings) }) { sheet = DisplaySheet.Size }
        SettingsHeading("Preview")
        PreviewRow(style.masked)
    }
    when (val current = sheet ?: return) {
        DisplaySheet.Schedule -> Panel(current.title, close) {
            var from by rememberSaveable { mutableStateOf(style.darkStart) }
            var until by rememberSaveable { mutableStateOf(style.darkEnd) }
            if (LocalDensity.current.fontScale >= 1.3f) {
                Input("Dark from", from, { from = it })
                Input("Light from", until, { until = it })
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { Input("Dark from", from, { from = it }) }
                Box(Modifier.weight(1f)) { Input("Light from", until, { until = it }) }
            }
            val valid = from != until && listOf(from, until).all {
                it.length == 5 && runCatching { LocalTime.parse(it) }.isSuccess
            }
            Text(if (valid) "Use 24-hour local time. Gasta switches themes at these times each day."
                else "Enter two different times in 24-hour format, such as 19:00 and 06:00.")
            Primary("Apply schedule", valid) {
                update(style.copy(mode = "Schedule", darkStart = from, darkEnd = until))
                close()
            }
            if (style.mode == "Schedule") TextButton({ update(style.copy(mode = "System")); close() }) {
                Text("Turn off schedule")
            }
        }
        DisplaySheet.Font, DisplaySheet.Size -> Panel(current.title, close) {
            PreviewRow(style.masked)
            if (current == DisplaySheet.Font) {
                Choice("Plus Jakarta Sans", selected = !style.systemFont) { update(style.copy(systemFont = false)) }
                Choice("Device font", selected = style.systemFont) { update(style.copy(systemFont = true)) }
            } else TextSize.entries.forEach {
                Choice(it.name, selected = style.textSize == it) { update(style.copy(textSize = it)) }
            }
            Primary("Done", click = close)
        }
    }
}

@Composable
private fun PreviewRow(masked: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Illustration(R.drawable.art_food)
        Column(Modifier.weight(1f)) {
            Text("Lunch", style = MaterialTheme.typography.titleMedium)
            Text("Food · Today, 12:30 PM", style = MaterialTheme.typography.bodySmall)
        }
        Text(if (masked) HIDDEN else "−₱120.00", color = LocalGastaColors.current.debit, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun ThemeOption(name: String, selected: Boolean, modifier: Modifier, choose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.selectable(selected, role = Role.RadioButton, onClick = choose),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(shape = MaterialTheme.shapes.medium, border = androidx.compose.foundation.BorderStroke(
            if (selected) 2.dp else 1.dp, if (selected) colors.primary else LocalGastaColors.current.hairline)) {
            Box {
                Canvas(Modifier.fillMaxWidth().height(105.dp).clip(MaterialTheme.shapes.medium)) {
                    val w = size.width
                    val h = size.height
                    for (dark in listOf(false, true)) {
                        if (name == "Light" && dark || name == "Dark" && !dark) continue
                        clipRect(left = if (name == "System" && dark) w / 2 else 0f) {
                            drawRect(if (dark) Color(0xff0d1b30) else Color.White)
                            val blue = if (dark) Color(0xff8cc4ff) else Color(0xff0964d6)
                            drawRoundRect(blue, Offset(w * .09f, h * .31f), Size(w * .82f, h * .26f), CornerRadius(6.dp.toPx()))
                            drawRoundRect(if (dark) Color(0xff183454) else Color(0xffdaeaff),
                                Offset(w * .09f, h * .33f), Size(w * .82f, h * .25f), CornerRadius(6.dp.toPx()))
                            repeat(2) { i ->
                                val y = h * (.69f + i * .12f)
                                drawCircle(blue, 2.5.dp.toPx(), Offset(w * .13f, y))
                                drawLine(blue.copy(alpha = .45f), Offset(w * .24f, y), Offset(w * .62f, y), 3.dp.toPx())
                                drawLine(blue.copy(alpha = .45f), Offset(w * .73f, y), Offset(w * .9f, y), 3.dp.toPx())
                            }
                        }
                    }
                }
                Text("Gasta", Modifier.padding(9.dp), color = if (name == "Dark") Color(0xff8cc4ff) else Color(0xff0964d6),
                    style = MaterialTheme.typography.labelSmall)
                if (selected) Icon(painterResource(R.drawable.ic_check), null,
                    Modifier.align(Alignment.TopEnd).padding(7.dp).size(20.dp)
                        .background(colors.primary, CircleShape).padding(3.dp), tint = colors.onPrimary)
            }
        }
        Text(if (name == "System") "Follow device" else name, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium, color = if (selected) colors.primary else colors.onSurfaceVariant)
    }
}

@Composable
private fun PreferenceIcon(resource: Int) {
    Icon(painterResource(resource), null, Modifier.size(GastaSize.toolbarIcon),
        tint = MaterialTheme.colorScheme.primary)
}
