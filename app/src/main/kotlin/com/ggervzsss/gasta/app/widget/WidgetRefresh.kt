package com.ggervzsss.gasta.app.widget

import android.appwidget.AppWidgetManager
import com.ggervzsss.gasta.app.preferences
import com.ggervzsss.gasta.app.settings.DisplayPreferences
import kotlinx.coroutines.flow.first
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.edit
import androidx.work.*
import com.ggervzsss.gasta.app.GastaApplication
import com.ggervzsss.gasta.ledger.nextBoundary
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

class BudgetWidget : GastaWidget()
class ActionsWidget : GastaWidget()
class PresetsWidget : GastaWidget()
class BalanceWidget : GastaWidget()
class PaymentsWidget : GastaWidget()
class AnalyticsWidget : GastaWidget()
class RecentWidget : GastaWidget()
class MascotWidget : GastaWidget()

internal val providers = mapOf(
    BudgetWidget::class.java to Kind.Budget, ActionsWidget::class.java to Kind.Actions,
    PresetsWidget::class.java to Kind.Presets, BalanceWidget::class.java to Kind.Balance,
    PaymentsWidget::class.java to Kind.Payments, AnalyticsWidget::class.java to Kind.Analytics,
    RecentWidget::class.java to Kind.Recent, MascotWidget::class.java to Kind.Mascot,
)

internal val Context.widgets get() = getSharedPreferences("widgets", Context.MODE_PRIVATE)
internal fun Context.widgetSettings(id: Int): WidgetOptions? {
    val value = widgets.getString(id.toString(), null) ?: return null
    return runCatching { Json.decodeFromString<WidgetOptions>(value) }.getOrNull()
}

internal fun Context.widgetKind(id: Int): Kind? {
    val component = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider
    return providers.entries.find { ComponentName(this, it.key) == component }?.value
}

abstract class GastaWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = context.refreshWidgets(ids)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        context.refreshWidgets(intArrayOf(id))

    override fun onDeleted(context: Context, ids: IntArray) {
        context.widgets.edit { ids.forEach { remove(it.toString()) } }
        if (context.widgets.all.isEmpty()) WorkManager.getInstance(context).cancelAllWorkByTag(boundaryTag)
    }
}

private const val boundaryTag = "widget-day"
private val publishing = Mutex()

private const val requestedIds = "widget-ids"

internal fun Context.refreshWidgets(ids: IntArray? = null) {
    if (widgets.all.isEmpty() || ids?.isEmpty() == true) return
    // Resize bursts replace only their own request. A pending ledger-wide
    // publication and updates for other IDs must survive.
    val request = OneTimeWorkRequestBuilder<WidgetRefresh>()
    val name = if (ids == null) "widget-refresh" else {
        request.setInputData(workDataOf(requestedIds to ids))
        "widget-refresh-" + ids.sorted().joinToString("-")
    }
    WorkManager.getInstance(this).enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request.build())
}

internal suspend fun Context.publishWidgets(requested: IntArray? = null) = publishing.withLock {
    val manager = AppWidgetManager.getInstance(this)
    val ids = requested?.distinct()?.filter { widgets.contains(it.toString()) }
        ?: widgets.all.keys.mapNotNull { it.toIntOrNull() }
    if (ids.isEmpty()) return@withLock
    val store = (applicationContext as GastaApplication).ledger.get()
    val data = WidgetData(store.summary(), store)
    val generation = data.home.cursor.generation
    val theme = DisplayPreferences.read(preferences.data.first()).theme
    for (id in ids) {
        val kind = widgetKind(id) ?: continue
        val saved = widgetSettings(id) ?: continue
        val panel = widgetPanel(id, kind, saved.forLedger(generation), theme)
        val remote = try {
            panel.render(data)
            val alternate = if (panel.automatic) {
                Panel(this, kind, panel.options, panel.width, panel.height, !panel.dark, theme).render(data)
            } else null
            panel.remote(id, generation, alternate)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            widgetPanel(id, kind, saved, theme).apply { empty(kind.title, "Open Gasta", Link.Home) }.remote(id, generation)
        }
        if (saved == widgetSettings(id)) manager.updateAppWidget(id, remote)
    }
    // No repeating timer. Schedule only the next Manila rollover while a widget exists.
    val now = Instant.now()
    val next = nextBoundary(now)
    WorkManager.getInstance(this).enqueueUniqueWork(boundaryTag + next, ExistingWorkPolicy.KEEP,
        OneTimeWorkRequestBuilder<WidgetRefresh>().addTag(boundaryTag)
            .setInitialDelay(Duration.between(now, next)).build())
}

class WidgetRefresh(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        applicationContext.publishWidgets(inputData.getIntArray(requestedIds))
        Result.success()
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }
}
