package com.ggervzsss.gasta.app.widget

import android.graphics.Paint
import com.ggervzsss.gasta.app.R
import kotlin.math.min

internal val poses = listOf("Follow budget", "Coin", "Umbrella", "Resting", "Hop")
private val birds = listOf(
    R.drawable.widget_bird_0, R.drawable.widget_bird_1, R.drawable.widget_bird_2, R.drawable.widget_bird_3,
    R.drawable.widget_bird_4, R.drawable.widget_bird_5, R.drawable.widget_bird_6, R.drawable.widget_bird_7,
)

internal fun mood(active: Boolean, free: Long, total: Long) = when {
    !active -> 3
    free <= 0 -> 2
    free <= total / 5 -> 1
    else -> 0
}

internal suspend fun Panel.budget(data: WidgetData) {
    val p = data.position
    val active = data.home.active
    val free = p.available
    val used = data.budget().used
    val total = p.cash.toDouble() + used
    val state = mood(active, free, total.toLong())
    val pose = (poses.indexOf(options.pose) - 1).takeIf { it >= 0 } ?: state
    val art = birds[pose + if (dark) 4 else 0]
    val caption = listOf("On track", "Running low", "Fully allocated", "Ready to start?")[state]
    if (kind == Kind.Mascot) {
        val wide = format == 2
        val tiny = format == 0
        val cx = if (wide) w * .76f else w / 2
        val side = min(h * if (wide || tiny) .92f else .64f, w * if (wide) .45f else .92f)
        if (!tiny) {
            art(if (dark) R.drawable.art_flight_stars else R.drawable.art_flight_sun,
                if (wide) w * .9f else w * .81f, h * .2f, side * .28f)
            art(R.drawable.art_flight_cloud, if (wide) w * .59f else w * .18f, h * .28f, side * .4f)
        }
        art(art, cx, if (wide || tiny) h / 2 else h * .36f, side)
        if (!tiny) {
            val x = if (wide) inset else w / 2
            val width = if (wide) w * .48f else w - 16
            val align = if (wide) Paint.Align.LEFT else Paint.Align.CENTER
            val amount = options.amounts && active
            text(caption, x, h * (if (wide) if (amount) .39f else .5f else if (amount) .71f else .8f),
                width, if (wide) 18f else 14f, ink, true, align, true)
            if (amount) text(amount(free) + " left", x, h * if (wide) .61f else .86f, width,
                if (wide) 18f else 13f, amountColor, true, align, true)
        }
        target(options.tap)
        return
    }
    val compact = format == 0
    val showActions = options.buttons && h >= 128
    val bottom = if (showActions) h - 50 else h
    val size = if (!options.bird) 0f else min(w * if (compact) .29f else .34f, bottom * .9f)
    if (size > 0) art(art, w - size / 2 - 8, bottom * .42f, size)
    val width = w - 2 * inset - size
    text("Daily budget", inset, bottom * .22f, width, 14f, muted, fit = true)
    text(if (active) amount(free) else "Start today", inset, bottom * .51f, width,
        if (compact) 21f else 29f, amountColor, fit = true)
    if (active && options.meter) {
        val y = bottom * .77f
        pill(inset, y, inset + width, y + 6)
        val fraction = if (total > 0) (free / total).toFloat().coerceIn(0f, 1f) else 0f
        pill(inset, y, inset + width * fraction, y + 6, if (state == 1) red else accent)
    }
    if (active && format == 2) {
        text("Spent " + amount(used), inset, bottom * .91f, w / 2 - inset, 13f, muted, fit = true)
        text("Set aside " + amount(p.reserved), w - inset, bottom * .91f, w / 2 - inset, 13f,
            muted, true, Paint.Align.RIGHT, true)
    }
    target(Link.Home, bottom = bottom)
    if (showActions) buttons(if (active) options.actions.take(2) else listOf(Link.Add), top = bottom)
}
