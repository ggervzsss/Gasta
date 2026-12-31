package com.ggervzsss.gasta.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*

internal enum class DisplayPage(val title: String, val art: Int = R.drawable.ic_settings) {
    Main("Appearance"), Mode("Display mode", R.drawable.ic_moon), Styles("Styles"),
    Colors("Colors", R.drawable.ic_theme_palette), Background("Background", R.drawable.ic_theme_sky),
    Surfaces("Cards & surfaces", R.drawable.ic_cards), Dock("Floating dock", R.drawable.ic_theme_dock),
    Icons("Icons", R.drawable.ic_grid), Effects("Visual effects", R.drawable.ic_theme_stars),
    Text("Text", R.drawable.ic_theme_text), Widgets("Widgets", R.drawable.ic_theme_widgets), Saved("My themes", R.drawable.ic_theme_library),
    Preview("Live preview")
}

@Composable
internal fun DisplaySettings(style: Appearance, back: () -> Unit, update: (Appearance) -> Unit) {
    val theme = style.theme
    val night = LocalGastaColors.current.dark
    var editingDark by rememberSaveable(night, theme.dark != null) { mutableStateOf(night) }
    val look = theme.active(editingDark)
    var trail by rememberSaveable { mutableStateOf(listOf(DisplayPage.Main)) }
    var sample by rememberSaveable { mutableStateOf(Sample.Home) }
    var dialog by rememberSaveable { mutableStateOf(ThemeDialog.None) }
    val save: (ThemeOptions) -> Unit = { update(style.copy(theme = it)) }
    val edit: (Look) -> Unit = { save(theme.change(editingDark, it)) }
    val pop = { if (trail.size > 1) trail = trail.dropLast(1) else back() }
    val open: (DisplayPage) -> Unit = { target ->
        val existing = trail.indexOf(target)
        trail = if (existing >= 0) trail.take(existing + 1) else trail + target
        when (target) {
            DisplayPage.Surfaces -> sample = Sample.Analytics
            DisplayPage.Widgets -> sample = Sample.Widget
            DisplayPage.Background, DisplayPage.Mode, DisplayPage.Saved -> sample = Sample.Home
            else -> Unit
        }
    }
    NestedPages(trail, pop) { page ->
        Page(page.title, pop, gap = 4.dp, action = {
            when (page) {
                DisplayPage.Main, DisplayPage.Saved -> IconButton({ dialog = ThemeDialog.Save }) {
                    Icon(painterResource(if (page == DisplayPage.Saved) R.drawable.ic_plus else R.drawable.ic_save_theme),
                        "Save theme", tint = MaterialTheme.colorScheme.primary)
                }
                else -> IconButton({ open(DisplayPage.Main) }) {
                    Icon(painterResource(if (page == DisplayPage.Preview) R.drawable.ic_settings
                        else R.drawable.ic_theme_palette), "Appearance overview",
                        tint = MaterialTheme.colorScheme.primary)
                }
            }
        }) {
            if (theme.dark != null && page !in listOf(DisplayPage.Mode, DisplayPage.Text,
                    DisplayPage.Effects, DisplayPage.Widgets)) {
                OptionStrip(listOf("Light style", "Dark style"), if (editingDark) 1 else 0) { editingDark = it == 1 }
            }
            val split = {
                if (theme.dark == null) save(theme.copy(dark = theme.light))
                else if (theme.dark == theme.light) save(theme.copy(dark = null))
                else dialog = ThemeDialog.Join
            }
            val preview: @Composable () -> Unit = {
                PreviewDeck(sample, editingDark, theme, page == DisplayPage.Preview,
                    { sample = it }, { open(DisplayPage.Preview) })
            }
            when (page) {
                DisplayPage.Main -> {
                    preview()
                    LinkRow("Style", look.style?.name ?: "Custom") { open(DisplayPage.Styles) }
                    Presets(look, editingDark, edit)
                    fun modeText() = if (style.mode == "Schedule") "Scheduled" else style.mode
                    val entries = listOf(
                        DisplayPage.Mode to modeText(), DisplayPage.Colors to look.accent.title,
                        DisplayPage.Background to look.sky.name, DisplayPage.Surfaces to look.cards.title,
                        DisplayPage.Dock to look.dock.style.name, DisplayPage.Icons to look.icons.title,
                        DisplayPage.Effects to "", DisplayPage.Text to style.textSize.name,
                        DisplayPage.Widgets to theme.widgets.title, DisplayPage.Saved to theme.saved.size.toString(),
                    )
                    entries.forEach { (item, value) ->
                        LinkRow(item.title, value, item.art) { open(item) }
                        DividerLine()
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton({ dialog = ThemeDialog.Reset }) { Text("Restore defaults") }
                        TextButton({ open(DisplayPage.Preview) }) { Text("Full preview") }
                    }
                }
                DisplayPage.Mode -> {
                    PreviewFrame(Sample.Home, night, theme)
                    SettingsHeading("Display mode")
                    val modes = listOf("System", "Light", "Dark")
                    OptionStrip(modes, modes.indexOf(style.mode)) { update(style.copy(mode = modes[it])) }
                    LinkRow("Schedule dark mode", if (style.mode == "Schedule")
                        style.darkStart + " – " + style.darkEnd else "Off", R.drawable.ic_calendar) {
                        dialog = ThemeDialog.Schedule
                    }
                    ToggleRow("Two-finger swipe", style.swipe, "Swipe down to switch modes.") {
                        update(style.copy(swipe = it))
                    }
                    DividerLine()
                    SplitSwitch(theme, split)
                    LinkRow("Style", look.style?.name ?: "Custom") { open(DisplayPage.Styles) }
                    if (night) ToggleRow("OLED black", theme.black) { save(theme.copy(black = it)) }
                }
                DisplayPage.Styles -> {
                    preview()
                    SettingsHeading("Choose a style")
                    Presets(look, editingDark, edit)
                    SplitSwitch(theme, split)
                    LinkRow("Cards", look.cards.title) { open(DisplayPage.Surfaces) }
                    LinkRow("Background", look.sky.name) { open(DisplayPage.Background) }
                    LinkRow("Floating dock", look.dock.style.name) { open(DisplayPage.Dock) }
                    LinkRow("My themes", theme.saved.size.toString()) { open(DisplayPage.Saved) }
                    Primary("Save as new theme") { dialog = ThemeDialog.Save }
                }
                DisplayPage.Colors -> {
                    preview()
                    AccentSettings(look, editingDark, edit) { dialog = ThemeDialog.Accent }
                    LinkRow("Category icons", look.icons.title) { open(DisplayPage.Icons) }
                }
                DisplayPage.Background -> SkySettings(look, editingDark, theme, edit, save) {
                    dialog = ThemeDialog.Gradient
                }
                DisplayPage.Surfaces -> {
                    preview()
                    SettingsHeading("Surface style")
                    Cards.entries.forEach { card ->
                        SelectRow(card.title, card == look.cards) { edit(look.copy(cards = card)) }
                    }
                    SettingsHeading("Corners")
                    Options(Corners.entries, look.corners) { edit(look.copy(corners = it)) }
                    if (theme.opaque || theme.contrast) Text("Glass is limited by Visual effects.")
                }
                DisplayPage.Dock -> DockSettings(look, editingDark, theme, edit)
                DisplayPage.Icons -> IconSettings(look, editingDark, theme, edit) { open(DisplayPage.Colors) }
                DisplayPage.Effects -> EffectSettings(theme, night, save)
                DisplayPage.Text -> {
                    PreviewFrame(Sample.Home, night, theme)
                    SettingsHeading("Font")
                    SelectRow("Plus Jakarta Sans", !style.systemFont) { update(style.copy(systemFont = false)) }
                    SelectRow("Device font", style.systemFont) { update(style.copy(systemFont = true)) }
                    SettingsHeading("Text size")
                    TextSize.entries.forEach { size ->
                        SelectRow(size.name, style.textSize == size) { update(style.copy(textSize = size)) }
                    }
                }
                DisplayPage.Widgets -> {
                    PreviewFrame(Sample.Widget, night, theme)
                    SettingsHeading("Widget appearance")
                    WidgetFinish.entries.forEach { item ->
                        SelectRow(item.title, item == theme.widgets) { save(theme.copy(widgets = item)) }
                    }
                    SettingsHeading("Widget mode")
                    Options(WidgetMode.entries, theme.widgetMode) { save(theme.copy(widgetMode = it)) }
                    Text("Automatic follows the device. Individual widget settings take priority.",
                        style = MaterialTheme.typography.bodySmall)
                }
                DisplayPage.Saved -> SavedThemes(theme, editingDark, edit, save) { dialog = ThemeDialog.Reset }
                DisplayPage.Preview -> preview()
            }
        }
    }
    ThemeDialogs(dialog, style, editingDark, update, { dialog = ThemeDialog.None }) { open(DisplayPage.Saved) }
}

@Composable
private fun SplitSwitch(theme: ThemeOptions, split: () -> Unit) {
    ToggleRow("Separate styles", theme.dark != null, "Choose a different look for light and dark.") { split() }
}

@Composable
internal fun LinkRow(title: String, value: String, art: Int? = null, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clickable(role = Role.Button, onClick = open)
        .padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val colors = MaterialTheme.colorScheme
        if (art != null) Icon(painterResource(art), null, Modifier.size(21.dp), tint = colors.primary)
        val stack = LocalDensity.current.fontScale > 1.16f
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (stack && value.isNotEmpty()) Text(value, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        if (art == R.drawable.ic_theme_palette) {
            Spacer(Modifier.size(12.dp).background(colors.primary, CircleShape))
        }
        if (!stack) Text(value, Modifier.widthIn(max = 122.dp), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(17.dp), tint = colors.primary)
    }
}

@Composable
internal fun SelectRow(text: String, active: Boolean, change: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(active, role = Role.RadioButton, onClick = change),
        verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        RadioButton(active, null)
    }
}

@Composable
internal fun <T : Enum<T>> Options(items: List<T>, value: T, choose: (T) -> Unit) {
    if (LocalDensity.current.fontScale > 1.2f && items.size >= 3) {
        Column(Modifier.selectableGroup()) {
            items.forEach { SelectRow(it.name, it == value) { choose(it) } }
        }
    } else OptionStrip(items.map { it.name }, items.indexOf(value)) { choose(items[it]) }
}
