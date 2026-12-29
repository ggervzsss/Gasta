package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlin.math.*

/** Clockwise from twelve. Minute selection includes every tick, not just printed labels. */
internal fun clockNumber(x: Float, y: Float, minutes: Boolean): Int {
    val count = if (minutes) 60 else 12
    val tick = (atan2(x, -y) * count / (2 * PI)).roundToInt().mod(count)
    return if (!minutes && tick == 0) 12 else tick
}

@Composable
internal fun ClockFace(minutes: Boolean, selected: Int?, pick: (Int) -> Unit, finish: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val text = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleSmall
    val onPick by rememberUpdatedState(pick)
    val onFinish by rememberUpdatedState(finish)
    val count = if (minutes) 60 else 12
    Canvas(Modifier.widthIn(max = 260.dp).fillMaxWidth().aspectRatio(1f)
        .semantics {
            contentDescription = if (minutes) "Minute dial" else "Hour dial"
            val min = if (minutes) 0 else 1
            progressBarRangeInfo = ProgressBarRangeInfo((selected ?: min).toFloat(),
                min.toFloat()..(min + count - 1).toFloat(), count - 2)
            setProgress {
                onPick(it.roundToInt().coerceIn(min, min + count - 1))
                true
            }
        }.pointerInput(minutes) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val center = Offset(size.width / 2f, size.height / 2f)
                val start = down.position - center
                if (start.getDistance() !in center.x * .32f..center.x) return@awaitEachGesture
                down.consume()
                onPick(clockNumber(start.x, start.y, minutes))
                while (true) {
                    val event = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (event.isConsumed) break
                    val point = event.position - center
                    if (point.getDistance() >= center.x * .32f) onPick(clockNumber(point.x, point.y, minutes))
                    event.consume()
                    if (!event.pressed) {
                        onFinish()
                        break
                    }
                }
            }
        }) {
        val radius = size.minDimension / 2
        fun at(tick: Int, scale: Float): Offset {
            val radians = PI * tick / 30
            return center + Offset(sin(radians).toFloat(), -cos(radians).toFloat()) * (radius * scale)
        }
        drawCircle(colors.surfaceContainer)
        if (minutes) repeat(60) {
            drawCircle(if (selected == it) colors.primary else colors.outline,
                if (it % 5 == 0) 1.6.dp.toPx() else .8.dp.toPx(), at(it, .94f))
        }
        val hand = selected?.let { if (minutes) it else it % 12 * 5 }
        if (hand != null) {
            val end = at(hand, .76f)
            drawLine(colors.primary, center, end, 2.5.dp.toPx(), StrokeCap.Round)
            if (hand % 5 == 0) drawCircle(colors.primary, radius * .15f, end)
            else drawCircle(colors.primary, 4.dp.toPx(), end)
        }
        drawCircle(colors.primary, 5.dp.toPx())
        repeat(12) {
            val value = if (minutes) (it * 5).twoDigits() else (if (it == 0) 12 else it).toString()
            val layout = text.measure(value, style)
            val pos = at(it * 5, .76f)
            drawText(layout, color = if (hand == it * 5) colors.onPrimary else colors.onSurface,
                topLeft = pos - Offset(layout.size.width / 2f, layout.size.height / 2f))
        }
    }
}
