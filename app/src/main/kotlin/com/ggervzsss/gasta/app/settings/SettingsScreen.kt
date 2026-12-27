package com.ggervzsss.gasta.app.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.preferences
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.app.recovery.latestVerification
import com.ggervzsss.gasta.ledger.Catalog
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.first

private enum class PreferencePage { Main, Display, Vibration, About }

@Composable
internal fun SettingsScreen(
    style: Appearance, model: GastaModel, catalog: Catalog, back: () -> Unit, categories: () -> Unit,
    presets: () -> Unit, recovery: () -> Unit, reminders: () -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(PreferencePage.Main) }
    val pages = rememberSaveableStateHolder()
    val parent = { page = PreferencePage.Main }
    BackHandler(page != PreferencePage.Main, onBack = parent)
    val update: (Appearance) -> Unit = { model.preferences(it) }
    pages.SaveableStateProvider(page.name) {
        when (page) {
            PreferencePage.About -> About(model, parent, back)
            PreferencePage.Display -> DisplaySettings(style, parent, update)
            PreferencePage.Vibration -> HapticSettings(style, parent, update)
            PreferencePage.Main -> {
                val context = LocalContext.current.applicationContext
                var verified by remember { mutableStateOf<Long?>(null) }
                LedgerRead(Unit) { verified = context.preferences.data.first().latestVerification() }
                Page("Settings", back, gap = 6.dp) {
                    SettingsHeading("Organize")
                    Box(Modifier.guide(Tour.Options)) {
                        ActionRow(R.drawable.art_setting_categories, "Categories",
                            "${catalog.categories.count { !it.archived }} active", onClick = categories)
                    }
                    DividerLine()
                    ActionRow(R.drawable.art_setting_presets, "Quick Add presets",
                        "${catalog.pins.count { it != null }} of ${catalog.pins.size} pinned", onClick = presets)
                    SettingsHeading("Preferences")
                    ActionRow(R.drawable.art_setting_appearance, "Appearance", style.mode + " · " + style.textSize.name + " text") {
                        page = PreferencePage.Display
                    }
                    DividerLine()
                    ActionRow(R.drawable.art_setting_reminders, "Reminders", "Payments, loans and insights", onClick = reminders)
                    DividerLine()
                    ActionRow(R.drawable.art_setting_haptics, "Haptic feedback",
                        if (style.haptic) "On · Customize vibrations" else "Off") { page = PreferencePage.Vibration }
                    SettingsHeading("Personalization")
                    ToggleRow("Expense suggestions", style.expenseSuggestions,
                        "Suggest notes and categories from past purchases on this phone.") {
                        update(style.copy(expenseSuggestions = it))
                    }
                    DividerLine()
                    ToggleRow("Spending patterns", style.spendingPatterns,
                        "Spot repeat purchases and changes in weekly spending.") {
                        update(style.copy(spendingPatterns = it))
                    }
                    DividerLine()
                    ToggleRow("Spending estimates", style.spendingEstimates,
                        "Estimate personal spending in Analytics from recent weeks.") {
                        update(style.copy(spendingEstimates = it))
                    }
                    SettingsHeading("Your data")
                    ActionRow(R.drawable.art_setting_backup, "Backup & recovery", verified?.let(::verifiedLabel)
                        ?: "Portable backups and local recovery", onClick = recovery)
                    DividerLine()
                    ActionRow(if (LocalGastaColors.current.dark) R.drawable.art_mascot_dark else R.drawable.art_mascot_light,
                        "About Gasta", "Introduction, page tips and app details") { page = PreferencePage.About }
                }
            }
        }
    }
}

internal fun verifiedLabel(time: Long) = "Last verified · " + Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("MMM d, uuuu · h:mm a"))

@Composable
internal fun DividerLine() = HorizontalDivider(color = LocalGastaColors.current.hairline)

@Composable
internal fun SettingsHeading(label: String) {
    Text(label, Modifier.padding(top = 13.dp, bottom = 2.dp), style = MaterialTheme.typography.titleMedium)
}

@Composable
internal fun ToggleRow(
    label: String, checked: Boolean, detail: String = "",
    leading: @Composable (() -> Unit)? = null, onChange: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            if (detail.isNotBlank()) Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun HapticSettings(style: Appearance, back: () -> Unit, update: (Appearance) -> Unit) {
    var choose by rememberSaveable { mutableStateOf(false) }
    fun change(actions: Collection<Feedback>, yes: Boolean) = update(style.copy(
        feedback = if (yes) style.feedback + actions else style.feedback - actions.toSet()))
    Page("Haptic feedback", back, gap = 6.dp) {
        ToggleRow("Haptic feedback", style.haptic, "Use gentle vibrations in Gasta") { update(style.copy(haptic = it)) }
        if (style.haptic) {
            SettingsHeading("Interactions")
            Feedback.interactions.forEach { kind ->
                ToggleRow(kind.label, style.allows(kind)) { change(listOf(kind), it) }
                DividerLine()
            }
            SettingsHeading("When you save")
            val n = Feedback.saves.count(style::allows)
            ToggleRow("Transactions", n > 0, "Give feedback after a successful save") { change(Feedback.saves, it) }
            Choice("Choose actions", "$n of ${Feedback.saves.size} enabled") { choose = true }
        }
    }
    if (choose) Panel("Choose actions", { choose = false }) {
        Feedback.saves.forEach { kind ->
            ToggleRow(kind.label, style.allows(kind)) { change(listOf(kind), it) }
        }
        Primary("Done") { choose = false }
    }
}
