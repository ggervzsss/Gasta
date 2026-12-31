package com.ggervzsss.gasta.app.reminders

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.datastore.preferences.core.*
import androidx.work.*
import com.ggervzsss.gasta.app.GastaApplication
import com.ggervzsss.gasta.app.MainActivity
import com.ggervzsss.gasta.app.preferences
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.settings.DisplayPreferences
import com.ggervzsss.gasta.ledger.*
import java.time.*
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Alerts(
    val enabled: Boolean = false,
    val idle: Boolean = false,
    val bills: Boolean = false,
    val loans: Boolean = false,
    val insight: Boolean = false,
    val details: Boolean = false,
    val quietStart: String = "22:00",
    val quietEnd: String = "07:00",
    val dueTime: String = "09:00",
    val idleMinutes: Int = 60,
    val cooldown: Int = 360,
) {
    fun quiet(time: LocalTime): Boolean {
        val start = LocalTime.parse(quietStart)
        val end = LocalTime.parse(quietEnd)
        return if (start <= end) time >= start && time < end else time >= start || time < end
    }

    fun due(date: LocalDate, now: LocalDateTime): Boolean {
        val distance = ChronoUnit.DAYS.between(now.toLocalDate(), date)
        return now.toLocalTime() >= LocalTime.parse(dueTime) &&
            (distance in listOf(7L,3L,1L,0L) || (distance < 0 && (-distance - 1) % 7 == 0L))
    }
}

val alertKey = stringPreferencesKey("reminders")
private val delivery = stringSetPreferencesKey("delivered")
private val last = longPreferencesKey("reminder-last")
private val activity = longPreferencesKey("last-foreground")
private const val work = "local-alerts"

private val Alerts.tracksIdle get() = enabled && idle

private fun Preferences.tracksIdle() = this[alertKey]?.let { raw ->
    try { Json.decodeFromString<Alerts>(raw).tracksIdle } catch (_: IllegalArgumentException) { false }
} == true

suspend fun Context.markVisible() {
    preferences.edit { prefs ->
        if (prefs.tracksIdle())
            prefs[activity] = System.currentTimeMillis()
    }
}

internal suspend fun Context.readAlerts() =
    preferences.data.first()[alertKey]?.let { Json.decodeFromString<Alerts>(it) } ?: Alerts()

internal suspend fun Context.configure(alerts: Alerts) {
    preferences.edit { prefs ->
        // Start counting from opt-in, never from a stale session before reminders were on.
        if (alerts.tracksIdle && !prefs.tracksIdle())
            prefs[activity] = System.currentTimeMillis()
        prefs[alertKey] = Json.encodeToString(alerts)
    }
    val manager = WorkManager.getInstance(this)
    getSystemService(NotificationManager::class.java).cancelAll()
    if (alerts.enabled) {
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(30, TimeUnit.MINUTES).build()
        manager.enqueueUniquePeriodicWork(work, ExistingPeriodicWorkPolicy.UPDATE, request).await()
    } else {
        manager.cancelUniqueWork(work).await()
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val app = applicationContext as GastaApplication

    override suspend fun doWork(): Result = try {
        checkNow()
        Result.success()
    } catch (e: CancellationException) { throw e }
    catch (_: Exception) { if (runAttemptCount == 0) Result.retry() else Result.failure() }

    private suspend fun checkNow() {
        val prefs = app.preferences.data.first()
        val alerts = prefs[alertKey]?.let { Json.decodeFromString<Alerts>(it) } ?: return
        if (!alerts.enabled || app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = app.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        val instant = Instant.now()
        val now = LocalDateTime.ofInstant(instant, ZoneId.systemDefault())
        if (alerts.quiet(now.toLocalTime())) return
        val ledger = app.ledger.get()
        val home = ledger.summary()
        val delivered = prefs[delivery].orEmpty()
        val prefix = "${home.cursor.generation}:${now.toLocalDate()}:"
        val patterns = DisplayPreferences.read(prefs).spendingPatterns
        val item = planNotice(alerts,home,instant,now,delivered,prefs[last],prefs[activity]) { day ->
            val amount = ledger.report(com.ggervzsss.gasta.ledger.Period(day.minusDays(6).toString(), day.toString())).spending
            val change = if (amount > 0 && patterns && alerts.details) {
                try {
                    ledger.spendingOutlook(instant, home.cursor)?.weeklyChange
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    null
                }
            } else null
            spendingSummary(amount, change)
        } ?: return
        val key = prefix + item.id
        val latest = app.preferences.data.first()
        if (!ledger.current(home) || !manager.areNotificationsEnabled() ||
            DisplayPreferences.read(latest).spendingPatterns != patterns ||
            latest[alertKey] != prefs[alertKey] || latest[activity] != prefs[activity] ||
            key in latest[delivery].orEmpty()) return
        val channel = NotificationChannel("reminders", "Local reminders", NotificationManager.IMPORTANCE_DEFAULT)
        manager.createNotificationChannel(channel)
        val intent = Intent(app, MainActivity::class.java).setAction("gasta." + item.target)
            .setIdentifier(key)
            .putExtra("notice", item.id)
            .putExtra("generation", home.cursor.generation)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val destination = PendingIntent.getActivity(app, item.target.hashCode(), intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = Notification.Builder(app, channel.id)
            .setSmallIcon(R.drawable.ic_wallet)
            .setContentTitle("Gasta")
            .setContentText(if (alerts.details) item.message else item.title)
            .setContentIntent(destination)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOnlyAlertOnce(true).setAutoCancel(true).build()
        manager.notify(key,0,notification)
        val sent = app.preferences.data.first()
        if (!ledger.current(home) || sent[alertKey] != prefs[alertKey]) {
            manager.cancel(key,0)
            return
        }
        app.preferences.edit {
            it[delivery] = (delivered.toList().takeLast(255) + key).toSet()
            it[last] = instant.toEpochMilli()
        }
    }

}

internal suspend fun planNotice(
    alerts: Alerts, home: Dashboard, instant: Instant, now: LocalDateTime,
    delivered: Set<String>, previous: Long?, foreground: Long?, weeklySpending: suspend (LocalDate) -> String?,
): Notice? {
        if (!alerts.enabled || alerts.quiet(now.toLocalTime())) return null
        val p = home.position
        val prefix = "${home.cursor.generation}:${now.toLocalDate()}:"
        val notices = mutableListOf<Notice>()
        if (alerts.bills) p.bills.values.filter { it.active && alerts.due(LocalDate.parse(it.due), now) }.forEach {
            notices += Notice("bill-${it.cycle}", "Bills", "A bill needs your attention", "${it.name} · due ${it.due}")
        }
        if (alerts.loans) {
            p.debts.filterValues { it.due > 0 }.forEach { (id, debt) ->
                val due = debt.plan?.dates(debt.due)?.firstOrNull { it.remaining > 0 }
                if (due != null && alerts.due(due.date,now)) {
                    notices += Notice("loan-$id-" + due.date, "Loans", "A loan payment is due",
                        debt.person + " · " + money(due.remaining) + " due " + due.date)
                }
            }
            if (p.debts.values.any { it.due > 0 && it.plan == null } && alerts.due(now.toLocalDate(),now))
                notices += Notice("loans", "Loans", "Review your outstanding loans", "You have open loan balances.")
        }
        val elapsed = instant.toEpochMilli() - (previous ?: 0)
        if ((elapsed < 0 || elapsed >= TimeUnit.MINUTES.toMillis(alerts.cooldown.toLong()))) {
            val idleTime = instant.toEpochMilli() - (foreground ?: instant.toEpochMilli())
            if (alerts.idle && idleTime >= TimeUnit.MINUTES.toMillis(alerts.idleMinutes.toLong()))
                notices += Notice("idle", "Home", "Check today’s activity", "Any purchases left to record?")
            if (alerts.insight && prefix + "insight" !in delivered && notices.none { prefix + it.id !in delivered }) {
                val day = LocalDate.parse(home.today)
                weeklySpending(day)?.let {
                    notices += Notice("insight", "Reports", "Your spending summary is ready", it)
                }
            }
        }
        return notices.firstOrNull { prefix + it.id !in delivered }
}

internal data class Notice(val id: String, val target: String, val title: String, val message: String)

internal fun spendingSummary(amount: Long, change: WeeklyChange?): String? {
    if (amount <= 0) return null
    if (change == null) return "Last seven budget days · " + money(amount)
    val direction = if (change.difference > 0) "more" else "less"
    return "Last seven complete days · " + money(kotlin.math.abs(change.difference)) + " $direction than usual"
}
