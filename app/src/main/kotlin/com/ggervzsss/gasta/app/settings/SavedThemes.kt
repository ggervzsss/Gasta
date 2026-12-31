package com.ggervzsss.gasta.app.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*

internal enum class ThemeDialog { None, Save, Schedule, Reset, Join, Accent, Gradient }

@Composable
internal fun ThemeDialogs(
    dialog: ThemeDialog, style: Appearance, dark: Boolean, update: (Appearance) -> Unit,
    close: () -> Unit, library: () -> Unit,
) {
    val theme = style.theme
    val look = theme.active(dark)
    val commit = { next: ThemeOptions -> update(style.copy(theme = next)); close() }
    when (dialog) {
        ThemeDialog.None -> Unit
        ThemeDialog.Accent, ThemeDialog.Gradient -> ColorEditor(look, dark, dialog == ThemeDialog.Gradient, close) {
            commit(theme.change(dark, it))
        }
        ThemeDialog.Save -> ThemeName(theme, null, close) {
            commit(theme.copy(saved = theme.saved + SavedLook(it, look)))
            library()
        }
        ThemeDialog.Schedule -> Panel("Schedule dark mode", close) {
            val finish = sheetFinish()
            var from by rememberSaveable { mutableStateOf(style.darkStart) }
            var until by rememberSaveable { mutableStateOf(style.darkEnd) }
            ProtectSheetChanges(from != style.darkStart || until != style.darkEnd)
            ClockField("Dark from", from) { from = it }
            ClockField("Light from", until) { until = it }
            val valid = from != until
            Text(if (valid) "Gasta switches themes at these local times each day."
                else "Choose different times for dark and light mode.")
            Primary("Apply schedule", valid) {
                finish { update(style.copy(mode = "Schedule", darkStart = from, darkEnd = until)); close() }
            }
            if (style.mode == "Schedule") TextButton({ finish { update(style.copy(mode = "System")); close() } }) {
                Text("Turn off schedule")
            }
        }
        ThemeDialog.Join -> AlertDialog(onDismissRequest = close, title = { Text("Use one style?") },
            text = { Text("Choose which style to keep in both modes. Save a theme first to keep a copy.") },
            confirmButton = {
                TextButton({ commit(theme.copy(light = theme.active(true), dark = null)) }) { Text("Use dark style") }
            }, dismissButton = {
                TextButton(close) { Text("Cancel") }
                TextButton({ commit(theme.copy(dark = null)) }) { Text("Use light style") }
            })
        ThemeDialog.Reset -> AlertDialog(onDismissRequest = close, title = { Text("Restore appearance?") },
            text = { Text("Use Azure and Gasta blue in both modes. Keep saved themes, text, schedule and accessibility settings.") },
            confirmButton = { TextButton({ commit(theme.reset()) }) { Text("Restore defaults") } },
            dismissButton = { TextButton(close) { Text("Cancel") } })
    }
}

@Composable
private fun ThemeName(theme: ThemeOptions, original: String?, close: () -> Unit, save: (String) -> Unit) {
    Panel(if (original == null) "Save theme" else "Rename theme", close) {
        val finish = sheetFinish()
        var name by rememberSaveable { mutableStateOf(original.orEmpty()) }
        ProtectSheetChanges(name != original.orEmpty())
        val trimmed = name.trim()
        val used = theme.saved.any { it.name != original && it.name.equals(trimmed, true) }
        GastaField("Theme name", name, { name = it.take(40) },
            caption = if (used) "That name is in use" else "Up to 40 characters")
        Primary(if (original == null) "Save theme" else "Rename", trimmed.isNotEmpty() && !used) {
            finish { save(trimmed); close() }
        }
    }
}

private enum class Manage { Menu, Rename, Delete }

@Composable
internal fun SavedThemes(
    theme: ThemeOptions, dark: Boolean, edit: (Look) -> Unit, save: (ThemeOptions) -> Unit, reset: () -> Unit,
) {
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    var step by rememberSaveable { mutableStateOf(Manage.Menu) }
    val close = { target = null }
    val current = theme.active(dark)
    SettingsHeading("Current look")
    PreviewFrame(Sample.Home, dark, theme)
    Text(current.accent.title + " · " + (current.style?.name ?: "Custom"))
    SettingsHeading("Saved themes")
    if (theme.saved.isEmpty()) Text("Save your first theme with the + button.")
    theme.saved.forEach { item ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).clickable(role = Role.Button) { edit(item.look) }.padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.width(72.dp)) { Thumbnail(item.look, dark, item.look == current) }
                Column(Modifier.weight(1f)) {
                    Text(item.name, style = MaterialTheme.typography.titleMedium)
                    Text(item.look.accent.title + " · " + item.look.dock.style.name + " dock",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            IconButton({ target = item.name; step = Manage.Menu }) {
                Icon(painterResource(R.drawable.ic_more), "Manage " + item.name)
            }
        }
        DividerLine()
    }
    TextButton(reset) { Text("Restore default appearance") }
    val item = theme.saved.find { it.name == target } ?: return
    when (step) {
        Manage.Menu -> Panel(item.name, close) {
            val finish = sheetFinish()
            Choice("Apply theme") { finish { edit(item.look); close() } }
            Choice("Rename") { finish { step = Manage.Rename } }
            Choice("Duplicate") {
                val next = generateSequence(1) { it + 1 }.map { item.name.take(28) + " copy " + it }
                    .first { name -> theme.saved.none { it.name.equals(name, true) } }
                finish { save(theme.copy(saved = theme.saved + item.copy(name = next))); close() }
            }
            TextButton({ finish { step = Manage.Delete } }) { Text("Delete theme", color = MaterialTheme.colorScheme.error) }
        }
        Manage.Rename -> ThemeName(theme, item.name, close) { name ->
            save(theme.copy(saved = theme.saved.map { if (it == item) it.copy(name = name) else it }))
        }
        Manage.Delete -> AlertDialog(onDismissRequest = close, title = { Text("Delete theme?") },
            text = { Text("Remove “${item.name}” from My themes? Your current appearance will stay.") },
            confirmButton = {
                TextButton({ save(theme.copy(saved = theme.saved - item)); close() }) {
                    Text("Delete theme", color = MaterialTheme.colorScheme.error)
                }
            }, dismissButton = { TextButton(close) { Text("Cancel") } })
    }
}
