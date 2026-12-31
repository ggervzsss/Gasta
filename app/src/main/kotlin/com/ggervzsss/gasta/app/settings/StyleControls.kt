package com.ggervzsss.gasta.app.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import kotlin.math.roundToInt

@Composable
internal fun Presets(look: Look, night: Boolean, edit: (Look) -> Unit) {
    val count = if (LocalDensity.current.fontScale > 1.15f) 2 else 4
    Column(Modifier.selectableGroup()) {
        Style.entries.chunked(count).forEach { group ->
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                group.forEach { style ->
                    val selected = look.style == style
                    val next = look.preset(style)
                    Column(Modifier.weight(1f).selectable(selected, role = Role.RadioButton) { edit(next) }
                        .padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Thumbnail(next, night, selected)
                        Text(style.name, Modifier.padding(top = 5.dp), textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelMedium, color = if (selected)
                                MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Thumbnail(look: Look, night: Boolean, selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val palette = remember(look, night, context) { Palette(ThemeOptions(light = look), night, context.systemAccent(night)) }
    val shape = MaterialTheme.shapes.medium
    Box(Modifier.fillMaxWidth().height(68.dp).clip(shape).background(palette.background)
        .border(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant, shape)) {
        CompositionLocalProvider(LocalPalette provides palette) {
            Box(Modifier.matchParentSize().homeSky().padding(9.dp)) {
                Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                    .glassPanel(night, 9.dp, floating = true).padding(7.dp)) {
                    Spacer(Modifier.fillMaxWidth(.45f).height(3.dp).background(palette.muted, CircleShape))
                    Spacer(Modifier.height(4.dp))
                    Spacer(Modifier.fillMaxWidth(.75f).height(6.dp).background(palette.accent, CircleShape))
                }
                Box(Modifier.align(Alignment.BottomCenter).size(32.dp, 14.dp)
                    .background(palette.dockFill(night), CircleShape).border(1.dp, palette.line, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Spacer(Modifier.size(9.dp).background(palette.button, CircleShape))
                }
            }
        }
        if (selected) Icon(painterResource(R.drawable.ic_check), null, Modifier.align(Alignment.BottomEnd)
            .padding(3.dp).size(16.dp).background(colors.primary, CircleShape).padding(2.dp), tint = colors.onPrimary)
    }
}

@Composable
internal fun Adjust(
    label: String, n: Int, min: Int = 0, max: Int = 100, unit: String = "%",
    finish: () -> Unit = {}, change: (Int) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Text("$n$unit", color = MaterialTheme.colorScheme.primary)
    }
    val state = rememberSliderState(n.toFloat(), 0, min.toFloat()..max.toFloat())
    // Hex input, preset switches and resets can all change a slider from outside.
    SideEffect { if (state.value.roundToInt() != n) state.value = n.toFloat() }
    Slider(state, { state.value = it; change(it.roundToInt()) },
        Modifier.semantics { contentDescription = label }, onValueChangeFinished = finish)
}

@Composable
internal fun SkySettings(
    look: Look, night: Boolean, theme: ThemeOptions, edit: (Look) -> Unit, save: (ThemeOptions) -> Unit, custom: () -> Unit,
) {
    var intensity by remember(look) { mutableIntStateOf(look.intensity) }
    PreviewFrame(Sample.Home, night, theme.change(night, look.copy(intensity = intensity)))
    SettingsHeading("Home background")
    Options(Sky.entries, look.sky) { edit(look.copy(sky = it, intensity = it.intensity)) }
    if (look.sky != Sky.Plain) {
        Adjust("Intensity", intensity, finish = { edit(look.copy(intensity = intensity)) }) { intensity = it }
        SettingsHeading("Gradient color")
        listOf(GradientColor.Accent, GradientColor.Blue).forEach {
            SelectRow(it.name, look.gradient == it) { edit(look.copy(gradient = it)) }
        }
        LinkRow("Custom color", if (look.gradient == GradientColor.Custom) hexLabel(look.customSky) else "Choose", open = custom)
    }
    if (night) ToggleRow("OLED black", theme.black) { save(theme.copy(black = it)) }
}

@Composable
internal fun DockSettings(look: Look, night: Boolean, theme: ThemeOptions, edit: (Look) -> Unit) {
    val dock = look.dock
    var opacity by remember(dock) { mutableIntStateOf(dock.opacity) }
    val change = { next: DockStyle -> edit(look.copy(dock = next)) }
    SampleTheme(night, theme.change(night, look.copy(dock = dock.copy(opacity = opacity)))) {
        val surface = MaterialTheme.colorScheme.surface
        Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
            .clearAndSetSemantics { contentDescription = "Dock preview" }) {
            Column(Modifier.fillMaxWidth().frostUnderDock(surface, night).padding(12.dp)) { SampleRows() }
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = GastaSize.dockInset)) { SampleDock() }
        }
    }
    SettingsHeading("Dock style")
    Options(Dock.entries, dock.style) { change(dock.select(it)) }
    val glass = !theme.opaque && !theme.contrast && dock.style != Dock.Solid
    if (glass) {
        Adjust("Tint opacity", opacity, 10, 90, finish = { change(dock.copy(opacity = opacity)) }) { opacity = it }
        SettingsHeading("Blur")
        Options(Frost.entries, dock.blur) { change(dock.copy(blur = it)) }
        SettingsHeading("Tint color")
        Options(Tint.entries, dock.tint) { change(dock.copy(tint = it)) }
    } else if (dock.style != Dock.Solid) Text("Visual effects is keeping the dock opaque.")
    SettingsHeading("Border")
    Options(Edge.entries, dock.edge) { change(dock.copy(edge = it)) }
    if (glass) ToggleRow("Glass highlights", dock.shine) { change(dock.copy(shine = it)) }
    ToggleRow("Soft shadow", dock.shadow) { change(dock.copy(shadow = it)) }
    TextButton({ change(DockStyle()) }) { Text("Restore dock defaults") }
}

@Composable
internal fun IconSettings(look: Look, night: Boolean, theme: ThemeOptions, edit: (Look) -> Unit, colors: () -> Unit) {
    SampleTheme(night, theme) {
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large)
            .padding(12.dp)) {
            SampleRows()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(R.drawable.art_food, R.drawable.art_bus, R.drawable.art_jeepney, R.drawable.art_gift,
                    R.drawable.art_wallet).forEach { Illustration(it) }
            }
        }
    }
    SettingsHeading("Category icons")
    Icons.entries.forEach { SelectRow(it.title, it == look.icons) { edit(look.copy(icons = it)) } }
    DividerLine()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Illustration(if (night) R.drawable.art_mascot_dark else R.drawable.art_mascot_light, size = 52.dp)
        Text("The Gasta bird keeps its original blue.", style = MaterialTheme.typography.bodyMedium)
    }
    LinkRow("Accent color", look.accent.title, open = colors)
}

@Composable
internal fun EffectSettings(theme: ThemeOptions, dark: Boolean, save: (ThemeOptions) -> Unit) {
    var sample by remember { mutableStateOf(Sample.Home) }
    if (theme.reduced) PreviewFrame(sample, dark, theme)
    else AnimatedContent(sample, label = "Sample transition") { PreviewFrame(it, dark, theme) }
    SettingsHeading("Visibility")
    ToggleRow("Reduce transparency", theme.opaque, "Replace glass with solid surfaces.") { save(theme.copy(opaque = it)) }
    ToggleRow("Higher contrast", theme.contrast, "Strengthen text and control outlines.") { save(theme.copy(contrast = it)) }
    SettingsHeading("Motion")
    ToggleRow("Reduce motion", theme.reduced, "Simplify transitions and pause idle animation.") { save(theme.copy(reduced = it)) }
    Text("Android’s reduced motion preference takes priority.", style = MaterialTheme.typography.bodySmall)
    TextButton({ sample = if (sample == Sample.Home) Sample.Analytics else Sample.Home }) { Text("Preview transition") }
}
