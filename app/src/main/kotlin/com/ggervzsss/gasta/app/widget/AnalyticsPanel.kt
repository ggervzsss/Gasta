package com.ggervzsss.gasta.app.widget

import android.graphics.Paint
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import kotlin.math.abs

private fun Measures.value(metric: String) = when (metric) {
    "Money in" -> inflow
    "Money out" -> outflow
    "Net cash flow" -> inflow - outflow
    else -> spending
}

private data class Series(val total: Long, val byDay: Map<LocalDate, Long>, val parts: List<Pair<String, Long>>)

private suspend fun WidgetData.series(from: LocalDate, to: LocalDate, metric: String): Series {
    val range = Period(from.toString(), to.toString())
    if (metric == "Treats") {
        val entries = treats(range)
        val people = entries.groupBy { it.person }.values.map { group -> group.first().name to group.sumOf { it.cents } }
        return Series(entries.sumOf { it.cents }, entries.groupBy { LocalDate.parse(it.day) }
            .mapValues { it.value.sumOf { event -> event.cents } }, people)
    }
    val report = report(range)
    val parts = when (metric) {
        "Spending" -> report.categories.map { (category, value) ->
            val name = when (category) {
                is SpendingCategory.Custom -> position.catalog.category(category.id)?.name ?: "Other"
                else -> category.toString()
            }
            name to value
        }
        "Net cash flow" -> listOf("Money in" to report.inflow, "Money out" to report.outflow)
        else -> report.sources.map { (id, source) ->
            position.label(id) to if (metric == "Money in") source.inflow else source.outflow
        }
    }
    return Series(report.value(metric), report.daily.mapValues { it.value.value(metric) }, parts)
}

internal suspend fun Panel.analytics(data: WidgetData) {
    val unit = when (options.period) {
        "Today" -> ReportUnit.Day
        "This week" -> ReportUnit.Week
        else -> ReportUnit.Month
    }
    val start = unit.first(data.today)
    val metric = options.metric
    val series = data.series(start, data.today, metric)
    val compact = format == 0
    val breakdown = options.chart == "Breakdown"
    val statsWidth = if (compact) w - 2 * inset else w * .49f
    val top = if (format == 2) h * .59f else h
    text(metric, inset, top * .16f, statsWidth, 15f, fit = true)
    text(options.period, inset, top * .31f, statsWidth, 12f, muted, false)
    text(amount(series.total), inset, top * .5f, statsWidth, if (compact) 21f else 26f, amountColor, fit = true)
    if (options.comparison && options.amounts) {
        val range = unit.previous(data.today, data.today)
        val previous = data.series(LocalDate.parse(range.from), LocalDate.parse(range.through), metric)
        text("Last " + unit.name.lowercase() + " " + amount(previous.total), inset,
            top * if (compact) .65f else .75f, statsWidth, 12f, muted, false, fit = true)
    }
    val colors = listOf(accent, 0xff25a6b9.toInt(), 0xff9079d7.toInt(), muted)
    val parts = if (breakdown || format == 2) series.parts.filter { it.second > 0 }.sortedByDescending { it.second }
        else emptyList()
    val chartLeft = if (compact) inset else w * .57f
    val chartWidth = w - inset - chartLeft
    val bottom = top - 12
    val height = if (compact) top * .19f else top * .64f
    if (breakdown) {
        val radius = minOf(height, chartWidth) * .4f
        val x = chartLeft + chartWidth / 2
        val y = bottom - height / 2
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = radius * .36f
        paint.color = wash
        canvas.drawCircle(x, y, radius, paint)
        val total = parts.sumOf { it.second.toDouble() }
        var angle = -90f
        parts.take(3).forEachIndexed { i, (_, value) ->
            val arc = (360 * (value / total)).toFloat()
            paint.color = colors[i]
            canvas.drawArc(x - radius, y - radius, x + radius, y + radius, angle, arc, false, paint)
            angle += arc
        }
        paint.style = Paint.Style.FILL
    } else if (options.chart == "Trend") {
        val days = if (unit == ReportUnit.Month) start.lengthOfMonth() else 7
        val first = if (unit == ReportUnit.Day) data.today.minusDays(6) else start
        val trend = if (unit == ReportUnit.Day) data.series(data.today.minusDays(6), data.today, metric) else series
        val step = chartWidth / days
        val max = trend.byDay.values.maxOfOrNull { abs(it.toDouble()) }?.coerceAtLeast(1.0) ?: 1.0
        val signed = trend.byDay.values.any { it < 0 }
        val labels = !compact && days == 7
        val baseline = bottom - (if (labels) 16 else 0) - if (signed) height / 2 else 0f
        repeat(days) { i ->
            val day = first.plusDays(i.toLong())
            val value = trend.byDay[day] ?: 0
            val end = baseline - (value / max).toFloat() * if (signed) height / 2 else height
            val left = chartLeft + step * i
            if (labels) text(day.dayOfWeek.name.take(1), left + step * .355f, bottom - 4, step, 10f,
                muted, false, Paint.Align.CENTER)
            pill(left, minOf(end, baseline) - 1, left + step * .71f, maxOf(end, baseline) + 1,
                if (value < 0) red else if (value == 0L) wash else accent)
        }
    } else if (!compact) art(Link.Reports.icon, w * .77f, top / 2, minOf(76f, top * .6f))
    if (format == 2) {
        val step = (h - top - 9) / 3
        parts.take(3).forEachIndexed { i, (name, value) ->
            val y = top + step * (i + .5f)
            pill(inset, y - 4, inset + 8, y + 4, colors[i])
            text(name, inset + 16, y, w * .48f, 13f)
            text(amount(value), w - inset, y, w * .35f, 13f, align = Paint.Align.RIGHT, fit = true)
        }
    }
    target(Link.Reports)
}
