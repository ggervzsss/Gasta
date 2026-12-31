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
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.app.settings.DividerLine
import com.ggervzsss.gasta.app.settings.SettingsHeading
import com.ggervzsss.gasta.app.settings.ToggleRow
import kotlinx.serialization.json.Json

private val alertSaver = Saver<Alerts, String>(save = { Json.encodeToString(it) }, restore = { Json.decodeFromString(it) })

@Composable
fun ReminderScreen(model: GastaModel, back: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    var form by remember { mutableStateOf(Alerts()) }
    var ready by remember { mutableStateOf(false) }
    val notifications = remember(app) { app.getSystemService(NotificationManager::class.java) }
    // The screen can draw before ON_RESUME, including during the opening transition.
    var allowed by remember(notifications) { mutableStateOf(notifications.areNotificationsEnabled()) }
    var requested by rememberSaveable { mutableStateOf(false) }
    var asking by rememberSaveable { mutableStateOf(false) }
    var result by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var timing by rememberSaveable { mutableStateOf(false) }
    var quiet by rememberSaveable { mutableStateOf(false) }
    LedgerRead(model, onDismiss = back) {
        form = model.reminders()
        ready = true
    }
    LifecycleResumeEffect(Unit) {
        allowed = notifications.areNotificationsEnabled()
        onPauseOrDispose { }
    }
    fun save(next: Alerts) {
        val choice = if (next.anyEnabled()) next else next.copy(enabled = false)
        if (choice == form) return
        form = choice
        model.saveReminders(choice) { stored ->
            // A later tap may already be queued behind this write.
            if (form === choice) form = stored
        }
    }
    fun enable() = save(form.copy(enabled = true, bills = form.bills || !form.anyEnabled()))
    val permission = rememberLauncherForActivityResult(RequestPermission()) { result = it }
    // Android can recreate this page while the permission prompt is open.
    // Apply its answer only after reading the user's previous choices.
    LaunchedEffect(result, ready) {
        if (!ready || result == null) return@LaunchedEffect
        asking = false
        requested = true
        allowed = result == true && notifications.areNotificationsEnabled()
        if (allowed) enable() else save(form.copy(enabled = false))
        result = null
    }
    Page("Reminders", back) {
        if (!ready) {
            LoadingStatus("Reading reminders")
            return@Page
        }
        val enabled = form.enabled && allowed
        Box(Modifier.guide(Tour.Alerts)) {
            ToggleRow("Allow reminders", enabled) { on ->
                if (!asking) {
                    if (!on) save(form.copy(enabled = false))
                    else if (notifications.areNotificationsEnabled()) {
                        allowed = true
                        enable()
                    } else {
                        asking = true
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
        }
        if (!allowed && (requested || form.enabled)) {
            Text("Notifications are off for Gasta.", style = MaterialTheme.typography.bodyMedium)
            TextButton({
                context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }) { Text("Notification settings") }
        }
        if (enabled) {
            SettingsHeading("Remind me about")
            ToggleRow("Payments", form.bills, "Before, on and after the due date") { save(form.copy(bills = it)) }
            DividerLine()
            ToggleRow("Loans", form.loans, "Installments and outstanding balances") { save(form.copy(loans = it)) }
            DividerLine()
            ToggleRow("Unrecorded expenses", form.idle, "Check in after inactivity") { save(form.copy(idle = it)) }
            DividerLine()
            ToggleRow("Spending insights", form.insight, "Weekly spending and unusual changes") { save(form.copy(insight = it)) }
            SettingsHeading("Delivery")
            Choice("Reminder timing", "Check due items after " + form.dueTime) { timing = true }
            Choice("Quiet hours", if (form.quietStart == form.quietEnd) "Off" else form.quietStart + " – " + form.quietEnd) {
                quiet = true
            }
            ToggleRow("Show details", form.details, "Include names and amounts") {
                save(form.copy(details = it))
            }
            Text("Android may delay reminders.", style = MaterialTheme.typography.bodySmall)
        }
    }
    if (ready && (timing || quiet)) {
        val close = { timing = false; quiet = false }
        DeliveryTime(form, quiet, close) { save(it); close() }
    }
}

private fun Alerts.anyEnabled() = idle || insight || bills || loans

@Composable
private fun DeliveryTime(initial: Alerts, quiet: Boolean, close: () -> Unit, apply: (Alerts) -> Unit) {
    var draft by rememberSaveable(stateSaver = alertSaver) { mutableStateOf(initial) }
    Panel(if (quiet) "Quiet hours" else "Reminder timing", close) {
        val finish = sheetFinish()
        ProtectSheetChanges(draft != initial)
        if (quiet) {
            ClockField("Quiet from", draft.quietStart) { draft = draft.copy(quietStart = it) }
            ClockField("Quiet until", draft.quietEnd) { draft = draft.copy(quietEnd = it) }
            Text("Matching times turn quiet hours off. A range can continue past midnight.")
        } else {
            ClockField("Check due items after", draft.dueTime) { draft = draft.copy(dueTime = it) }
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
        Primary("Done") { finish { apply(draft) } }
    }
}
