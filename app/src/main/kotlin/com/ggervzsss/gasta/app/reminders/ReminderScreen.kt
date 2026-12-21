package com.ggervzsss.gasta.app.reminders

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ggervzsss.gasta.app.*
import java.time.LocalTime
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json

@Composable
fun ReminderScreen(model: GastaModel, back: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    var form by remember { mutableStateOf(Alerts()) }
    var ready by remember { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(false) }
    var requested by remember { mutableStateOf(false) }
    LedgerRead(Unit) {
        val raw = app.preferences.data.first()[alertKey]
        if (raw != null) form = Json.decodeFromString<Alerts>(raw)
        ready = true
    }
    LifecycleResumeEffect(Unit) {
        allowed = app.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        onPauseOrDispose { }
    }
    fun save() {
        model.launchChecked {
            app.configure(form)
            back()
        }
    }
    val permission = rememberLauncherForActivityResult(RequestPermission()) { yes ->
        requested = true
        allowed = yes
        if (yes) save()
    }
    Page("Reminders", back) {
        if (!ready) { CircularProgressIndicator(); return@Page }
        Choice("Local reminders", "Optional · delivery may be delayed by Android", form.enabled) {
            form = form.copy(enabled = !form.enabled)
        }
        if (form.enabled) {
            if (!allowed) {
                Text("Android notifications are off. You can keep using Gasta without reminders.")
                if (requested || form.enabled)
                    TextButton({ context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }) { Text("Notification settings") }
            }
            Choice("Bills", "7, 3 and 1 day before, on the due date, then overdue", form.bills) { form = form.copy(bills = !form.bills) }
            Choice("Loans", "Review outstanding balances", form.loans) { form = form.copy(loans = !form.loans) }
            Choice("Idle check-in", "Remind me to record purchases", form.idle) { form = form.copy(idle = !form.idle) }
            Choice("Spending insights", "Last seven budget days", form.insight) { form = form.copy(insight = !form.insight) }
            Choice("Show details", "Hidden amounts always stay private", form.details) { form = form.copy(details = !form.details) }
            Text("Local time · use 24-hour HH:mm")
            Input("Quiet from", form.quietStart, { form = form.copy(quietStart = it) })
            Input("Quiet until", form.quietEnd, { form = form.copy(quietEnd = it) })
            Input("Check due items after", form.dueTime, { form = form.copy(dueTime = it) })
            if (form.idle) {
                Text("Remind after inactivity")
                listOf(60,180,360).forEach { n ->
                    Choice("${n / 60} h", selected = n == form.idleMinutes) { form = form.copy(idleMinutes = n) }
                }
            }
            if (form.idle || form.insight) {
                Text("Minimum interval for tips")
                listOf(180,360,720).forEach { n ->
                    Choice("${n / 60} h", selected = n == form.cooldown) { form = form.copy(cooldown = n) }
                }
            }
        }
        val times = listOf(form.quietStart,form.quietEnd,form.dueTime)
        val valid = times.all { it.length == 5 && runCatching { LocalTime.parse(it) }.isSuccess }
        if (form.enabled && !valid) Text("Use a time such as 09:30.")
        val any = form.idle || form.insight || form.bills || form.loans
        if (form.enabled && !any) Text("Select at least one reminder.")
        Primary("Save reminders", !form.enabled || (valid && any)) {
            if (form.enabled && !allowed) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else save()
        }
    }
}
