package com.ggervzsss.gasta.app.widget

import android.graphics.Paint
import com.ggervzsss.gasta.app.activity.*
import com.ggervzsss.gasta.app.payments.art
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val clock = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
private val monthDay = DateTimeFormatter.ofPattern("MMM d", Locale.US)

internal fun Panel.lineRow(
    top: Float, height: Float, icon: Int, title: String, detail: String, value: String, tint: Int,
    link: Link, id: String?, time: String = "",
) {
    val mid = top + height / 2
    val compact = w < 220
    val subtitle = detail.isNotBlank() || time.isNotBlank()
    val x = if (compact) inset else inset + 38
    if (!compact) art(icon, inset + 15, mid, minOf(31f, height * .75f))
    val right = w - inset
    val price = (right - x) * if (compact) .5f else .42f
    val nameWidth = right - x - price - 4
    val y = mid - if (subtitle) 8 else 0
    text(title, x, y, nameWidth, 14f)
    text(value, right, y, price, 14f, tint, true, Paint.Align.RIGHT, true)
    if (subtitle) {
        text(detail, x, mid + 9, right - x - if (time.isBlank()) 0 else 63, 11.5f, muted, false)
        text(time, right, mid + 9, 62f, 11.5f, muted, false, Paint.Align.RIGHT)
    }
    target(link, id, top, top + height)
}

internal suspend fun Panel.recent(data: WidgetData, account: String? = null, start: Float = 42f) {
    val standalone = account == null
    val count = if (standalone) listOf(2, 4, 6)[format] else 2
    val source = account ?: options.source
    val rows = data.recent(if (standalone) options.filter else "All", source, count)
    if (standalone) {
        if (rows.isEmpty()) return empty("No transactions", "Open history", Link.History)
        text("Recent transactions", inset, 22f, w - 96, 16f, fit = true)
        text("History ›", w - inset, 22f, 66f, 13f, accent, align = Paint.Align.RIGHT)
        target(Link.History, bottom = start)
    }
    val step = (h - start - 7) / count
    rows.forEachIndexed { i, row ->
        val amount = row.activityAmount(source)
        val detail = when (options.subtitle) {
            "Note" -> row.entry.note
            "Source" -> row.effect.changes.keys.joinToString(" + ") { data.position.label(it) }
            else -> ""
        }
        val value = if (options.amounts) amount?.text().orEmpty() else "••••"
        val color = if (amount != null && amount.cents < 0) red else accent
        val time = LocalDateTime.parse(row.entry.localTime).format(if (row.entry.day == data.home.today) clock else monthDay)
        lineRow(start + step * i, step, row.activityArt(data.position), row.activityTitle(data.position, source),
            detail, value, color, Link.Receipt, row.entry.id, time)
    }
}

internal fun Panel.payments(data: WidgetData) {
    val due = data.payments(options)
    if (due.isEmpty()) return empty("Nothing due", options.horizon, Link.Bills)
    val count = listOf(1, 2, 5)[format]
    val total = due.mapNotNull { it.remaining }.total()
    val known = due.any { it.remaining != null }
    val sum = if (known) amount(total) + if (due.any { it.remaining == null }) " +" else "" else "Variable"
    val start = if (format == 0) h * .39f else 46f
    text("Payments · " + due.size, inset, 22f, if (format == 0) w - 2 * inset else w * .54f, 16f, fit = true)
    if (format > 0) text(sum, w - inset, 22f, w * .36f, 15f, amountColor, align = Paint.Align.RIGHT, fit = true)
    target(Link.Bills, bottom = start)
    val step = (h - start - 6) / count
    due.take(count).forEachIndexed { i, item ->
        val loan = item.kind == PaymentKind.Loan
        val date = item.date.format(monthDay)
        val late = item.date < data.today
        val whenDue = if (late) "Overdue · $date" else if (item.date == data.today) "Today" else date
        val link = if (loan) Link.Loans else Link.Bills
        val bill = data.position.bills[item.id]
        val key = if (loan) "loan-" + item.id + "-" + item.date
            else bill?.takeIf { it.due == item.date.toString() }?.let { "bill-" + it.cycle }
        val value = item.remaining?.let(::amount) ?: "Variable"
        if (format == 0) {
            text(item.name, inset, start + step * .14f, w - inset * 2)
            text(value, inset, start + step * .45f, w - inset * 2, 21f, amountColor, fit = true)
            text(whenDue, inset, start + step * .78f, w - inset * 2, 12f, if (late) red else muted)
            target(link, key, start)
        } else lineRow(start + step * i, step, item.art(data.position),
            item.name, whenDue, value, if (late) red else ink, link, key)
    }
}
