package com.ggervzsss.gasta.app.settings

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import java.util.Locale
import kotlin.math.roundToInt

internal fun hexLabel(rgb: Int) = String.format(Locale.ROOT, "#%06X", rgb and 0xffffff)

@Composable
internal fun AccentSettings(look: Look, night: Boolean, edit: (Look) -> Unit, custom: () -> Unit) {
    SettingsHeading("Accent color")
    val system = LocalContext.current.systemAccent(night)
    val size = if (LocalDensity.current.fontScale > 1.2f) 2 else 4
    Column(Modifier.selectableGroup()) {
        Accent.entries.chunked(size).forEach { group ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                group.forEach { option ->
                    val selected = look.accent == option
                    val next = look.copy(accent = option)
                    val color = next.color(night, system)
                    val mark = MaterialTheme.colorScheme.primary
                    Column(Modifier.weight(1f).selectable(selected, role = Role.RadioButton) {
                        if (option == Accent.Custom) custom() else edit(next)
                    }, horizontalAlignment = Alignment.CenterHorizontally) {
                        val fill = if (option == Accent.Custom && !selected) Modifier.background(
                            Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan,
                                Color.Blue, Color.Magenta, Color.Red)), CircleShape) else Modifier.background(color, CircleShape)
                        Box(Modifier.size(46.dp).then(if (selected) Modifier.border(2.dp, mark, CircleShape) else Modifier)
                            .padding(5.dp).then(fill), contentAlignment = Alignment.Center) {
                            if (selected) Icon(painterResource(R.drawable.ic_check), null,
                                tint = if (color.luminance() > .18f) Color.Black else Color.White)
                        }
                        Text(option.title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
    SettingsHeading("Financial colors")
    FlowExample()
}

@Composable
internal fun FlowExample() {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text("↙ Money in", Modifier.weight(1f))
        Text("+₱500.00", color = MaterialTheme.colorScheme.tertiary)
    }
    DividerLine()
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text("↗ Money out", Modifier.weight(1f))
        Text("−₱95.00", color = LocalGastaColors.current.debit)
    }
}

private fun channels(rgb: Int) = FloatArray(3).also { ColorUtils.colorToHSL(rgb or AndroidColor.BLACK, it) }

@Composable
internal fun ColorEditor(look: Look, night: Boolean, gradient: Boolean, close: () -> Unit, apply: (Look) -> Unit) {
    val initial = if (gradient) look.customSky else look.custom
    Panel(if (gradient) "Gradient color" else "Custom color", close) {
        val finish = sheetFinish()
        var raw by rememberSaveable { mutableStateOf(hexLabel(initial)) }
        var hsl by rememberSaveable { mutableStateOf(channels(initial)) }
        val digits = raw.removePrefix("#")
        val value = digits.takeIf { it.length == 6 && it.all { c -> c.digitToIntOrNull(16) != null } }?.toIntOrNull(16)
        val rgb = value ?: initial
        val next = if (gradient) look.copy(gradient = GradientColor.Custom, customSky = rgb)
            else look.copy(accent = Accent.Custom, custom = rgb)
        ProtectSheetChanges(raw != hexLabel(initial))
        val theme = LocalPreferences.current.theme.change(night, next)
        if (gradient) PreviewFrame(Sample.Home, night, theme)
        else SampleTheme(night, theme) {
            Surface(shape = MaterialTheme.shapes.large) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Available today")
                    BudgetAmount("₱1,250.00")
                    Text("Adjusted color  " + hexLabel(LocalPalette.current.accent.toArgb()),
                        color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        GastaField("Hex color", raw, { text ->
            raw = text.trim().take(7)
            val input = raw.removePrefix("#")
            if (input.length == 6) input.toIntOrNull(16)?.let { hsl = channels(it) }
        }, caption = "Use six digits, such as #8055C4", trailing = {
            Spacer(Modifier.size(28.dp).background(rgb.rgb(), CircleShape))
        })
        listOf("Hue", "Saturation", "Lightness").forEachIndexed { i, title ->
            val factor = if (i == 0) 1 else 100
            Adjust(title, (hsl[i] * factor).roundToInt(), max = if (i == 0) 360 else 100,
                unit = if (i == 0) "°" else "%") { amount ->
                hsl = hsl.copyOf().apply { this[i] = amount.toFloat() / factor }
                raw = hexLabel(ColorUtils.HSLToColor(hsl))
            }
        }
        Primary("Apply color", value != null) { finish { apply(next); close() } }
    }
}
