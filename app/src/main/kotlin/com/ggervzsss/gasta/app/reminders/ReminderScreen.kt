package com.ggervzsss.gasta.app.reminders

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.preferences
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.app.settings.DividerLine
import com.ggervzsss.gasta.app.settings.SettingsHeading
import com.ggervzsss.gasta.app.settings.ToggleRow
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

private val alertSaver = Saver<Alerts, String>(save = { Json.encodeToString(it) }, restore = { Json.decodeFromString(it) })

@Composable
fun ReminderScreen(model: GastaModel, back: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    var form by rememberSaveable(stateSaver = alertSaver) { mutableStateOf(Alerts()) }
    var ready by rememberSaveable { mutableStateOf(false) }
    val notifications = remember(app) { app.getSystemService(NotificationManager::class.java) }
    // The screen can draw before ON_RESUME, including during the opening transition.
    var allowed by remember(notifications) { mutableStateOf(notifications.areNotificationsEnabled()) }
    var requested by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var timing by rememberSaveable { mutableStateOf(false) }
    var quiet by rememberSaveable { mutableStateOf(false) }
    LedgerRead(Unit) {
        if (!ready) {
            val raw = app.preferences.data.first()[alertKey]
            if (raw != null) form = Json.decodeFromString<Alerts>(raw)
            ready = true
        }
    }
    LifecycleResumeEffect(Unit) {
        allowed = notifications.areNotificationsEnabled()
        onPauseOrDispose { }
    }
    fun save() {
        if (saving) return
        saving = true
        val choice = form
        model.launchChecked {
            try {
                app.configure(choice)
                back()
            } finally { saving = false }
        }
    }
    val permission = rememberLauncherForActivityResult(RequestPermission()) { yes ->
        requested = true
        allowed = yes
        if (yes) save()
    }
    Page("Reminders", back) {
        if (!ready || saving) {
            LoadingStatus(if (saving) "Saving reminders" else "Reading reminders")
            return@Page
        }
        Box(Modifier.guide(Tour.Alerts)) {
            ToggleRow("Allow reminders", form.enabled, "On this device") {
                form = form.copy(enabled = it, bills = form.bills || it && !form.anyEnabled())
            }
        }
        if (form.enabled) {
            if (!allowed) {
                Text(if (requested) "Permission denied. Android won’t deliver reminders. Your choices are still here."
                    else "Android notifications are off. You can keep using Gasta without reminders.")
                if (requested) TextButton({
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }) { Text("Notification settings") }
            }
            SettingsHeading("Remind me about")
            ToggleRow("Payments", form.bills, "Before, on and after the due date") { form = form.copy(bills = it) }
            DividerLine()
            ToggleRow("Loans", form.loans, "Installments and outstanding balances") { form = form.copy(loans = it) }
            DividerLine()
            ToggleRow("Unrecorded expenses", form.idle, "Check in after inactivity") { form = form.copy(idle = it) }
            DividerLine()
            ToggleRow("Spending insights", form.insight, "Weekly spending and changes from your usual pattern") { form = form.copy(insight = it) }
            SettingsHeading("Delivery")
            Choice("Reminder timing", "Check due items after " + form.dueTime) { timing = true }
            Choice("Quiet hours", if (form.quietStart == form.quietEnd) "Off" else form.quietStart + " – " + form.quietEnd) {
                quiet = true
            }
            ToggleRow("Show details", form.details, "Include names and amounts in reminder notifications.") {
                form = form.copy(details = it)
            }
            if (!form.anyEnabled()) Text("Choose at least one reminder.", color = MaterialTheme.colorScheme.error)
            Text("Android may delay reminders.", style = MaterialTheme.typography.bodySmall)
        }
        Primary("Save reminders", !form.enabled || form.anyEnabled()) {
            if (form.enabled && !allowed) asking = true else save()
        }
    }
    if (asking) Panel("Allow notifications?", { asking = false }) {
        Text("Gasta checks your choices on this device. By default, notifications omit names and amounts.")
        Text("Tap a reminder to review it. You can finish an open expense first.")
        Primary("Continue") { asking = false; permission.launch(Manifest.permission.POST_NOTIFICATIONS) }
        TextButton({ asking = false }, Modifier.fillMaxWidth()) { Text("Not now") }
    }
    if (timing || quiet) {
        val close = { timing = false; quiet = false }
        DeliveryTime(form, quiet, close) { form = it; close() }
    }
}

private fun Alerts.anyEnabled() = idle || insight || bills || loans

@Composable
private fun DeliveryTime(initial: Alerts, quiet: Boolean, close: () -> Unit, apply: (Alerts) -> Unit) {
    var draft by rememberSaveable(stateSaver = alertSaver) { mutableStateOf(initial) }
    val times = if (quiet) listOf(draft.quietStart, draft.quietEnd) else listOf(draft.dueTime)
    val valid = times.all { it.length == 5 && runCatching { LocalTime.parse(it) }.isSuccess }
    Panel(if (quiet) "Quiet hours" else "Reminder timing", close) {
        Text("Use local time in 24-hour format.")
        if (quiet) {
            Input("Quiet from", draft.quietStart, { draft = draft.copy(quietStart = it) })
            Input("Quiet until", draft.quietEnd, { draft = draft.copy(quietEnd = it) })
            Text("Matching times turn quiet hours off. A range can continue past midnight.")
        } else {
            Input("Check due items after", draft.dueTime, { draft = draft.copy(dueTime = it) })
            Text("Checks run 7, 3 and 1 day before, on the due date, the next day and weekly while overdue.")
            if (draft.idle) {
                SettingsHeading("Remind after inactivity")
                listOf(60, 180, 360).forEach { n ->
                    Choice("${n / 60} h", selected = n == draft.idleMinutes) { draft = draft.copy(idleMinutes = n) }
                }
            }
            if (draft.idle || draft.insight) {
                SettingsHeading("Minimum interval for tips")
                listOf(180, 360, 720).forEach { n ->
                    Choice("${n / 60} h", selected = n == draft.cooldown) { draft = draft.copy(cooldown = n) }
                }
            }
        }
        if (!valid) Text("Use a time such as 09:30.", color = MaterialTheme.colorScheme.error)
        Primary("Done", valid) { apply(draft) }
    }
}
