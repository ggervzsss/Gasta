package com.ggervzsss.gasta.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.util.TypedValue.COMPLEX_UNIT_DIP
import android.widget.RemoteViews
import com.ggervzsss.gasta.app.MainActivity
import com.ggervzsss.gasta.app.R

internal suspend fun Panel.render(data: WidgetData): Panel = apply {
    when (kind) {
        Kind.Mascot, Kind.Budget -> budget(data)
        Kind.Actions -> actions()
        Kind.Presets -> presets(data.position)
        Kind.Balance -> balance(data)
        Kind.Payments -> payments(data)
        Kind.Analytics -> analytics(data)
        Kind.Recent -> recent(data)
    }
}

internal fun Context.destination(link: Link, id: String?, generation: String?): Intent {
    val floating = link == Link.Expense || link == Link.Quick
    return Intent(this, if (floating) FloatingExpense::class.java else MainActivity::class.java).apply {
        action = "gasta.widget." + link.name
        putExtra("notice", id)
        putExtra("generation", generation)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}

internal fun Panel.remote(widget: Int, generation: String?, alternate: Panel? = null): RemoteViews =
    RemoteViews(context.packageName, R.layout.widget_surface).apply {
        if (alternate == null) setImageViewBitmap(R.id.widget_image, bitmap)
        else {
            val light = if (dark) alternate else this@remote
            val night = if (dark) this@remote else alternate
            setIcon(R.id.widget_image, "setImageIcon", Icon.createWithBitmap(light.bitmap), Icon.createWithBitmap(night.bitmap))
        }
        removeAllViews(R.id.widget_targets)
        targets.forEachIndexed { index, item ->
            val cell = RemoteViews(context.packageName, R.layout.widget_target)
            val bounds = item.bounds
            val hit = R.id.widget_hit
            cell.setViewLayoutMargin(hit, RemoteViews.MARGIN_LEFT, bounds.left, COMPLEX_UNIT_DIP)
            cell.setViewLayoutMargin(hit, RemoteViews.MARGIN_TOP, bounds.top, COMPLEX_UNIT_DIP)
            cell.setViewLayoutWidth(hit, bounds.width(), COMPLEX_UNIT_DIP)
            cell.setViewLayoutHeight(hit, bounds.height(), COMPLEX_UNIT_DIP)
            cell.setContentDescription(hit, item.description)
            val intent = context.destination(item.link, item.id, generation)
            // A tap on an old row must never resolve to the new item occupying its slot.
            intent.identifier = listOf(widget, index, generation, item.id).joinToString("/")
            cell.setOnClickPendingIntent(hit, PendingIntent.getActivity(context, widget, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            addView(R.id.widget_targets, cell)
        }
    }

internal fun Context.widgetDimensions(id: Int, kind: Kind): Pair<Int, Int> {
    val info = AppWidgetManager.getInstance(this).getAppWidgetOptions(id)
    fun dimension(key: String, fallback: Int) = info.getInt(key).takeIf { it > 0 } ?: fallback
    val width = dimension(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320)
    val height = dimension(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, if (kind == Kind.Actions) 70 else 150)
    return width to height
}

internal fun Context.widgetPanel(id: Int, kind: Kind, options: WidgetOptions,
    theme: com.ggervzsss.gasta.app.settings.ThemeOptions = com.ggervzsss.gasta.app.settings.ThemeOptions(),
): Panel {
    val (width, height) = widgetDimensions(id, kind)
    return Panel(this, kind, options, width, height, theme = theme)
}
