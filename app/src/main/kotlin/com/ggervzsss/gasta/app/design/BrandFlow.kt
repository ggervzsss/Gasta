package com.ggervzsss.gasta.app.design

import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

private val dayWave by lazy { colorWave(false) }
private val nightWave by lazy { colorWave(true) }

private fun colorWave(dark: Boolean): List<Color> {
    val ink = if (dark) listOf(Color(0xff619ffb), NightAccent, NightAmount, Color.White)
        else listOf(Color(0xff084298), Color(0xff0d63c8), Color(0xff1070e0), Color(0xff38bdf8))
    val base = if (dark) .93f else .84f
    return List(500) { i ->
        val wave = ((sin(2 * PI * i / 500) + 1) / 2).pow(2.4).toFloat()
        val position = wave * 3
        val index = position.toInt().coerceAtMost(2)
        lerp(ink[index], ink[index + 1], position - index).copy(alpha = base + (1 - base) * wave)
    }
}

/** Mask the cached wave with shaped text to avoid laying out spans on every frame. */
internal fun Modifier.wordmarkFlow(
    dark: Boolean, motion: HomeMotion?, layout: () -> TextLayoutResult?,
): Modifier {
    if (motion == null) return this
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
        val text = layout()
        val edges = List(6) { i ->
            when {
                i == 0 -> 0f
                i == 5 -> size.width
                else -> text?.getBoundingBox(i)?.left?.let { kotlin.math.round(it) } ?: size.width * i / 5
            }
        }
        val cycle = if (dark) nightWave else dayWave
        onDrawWithContent {
            drawContent()
            val sample = motion.phaseMillis / 5
            for (i in 0..4) {
                val color = cycle[(sample + 500 - 60 * i) % 500]
                drawRect(color, Offset(edges[i], 0f), Size(edges[i + 1] - edges[i], size.height),
                    blendMode = BlendMode.SrcIn)
            }
        }
    }
}

internal fun crest(t: Float, start: Float, duration: Float): Float {
    val fraction = (t - start) / duration
    if (fraction !in 0f..1f) return 0f
    val s = sin(PI * fraction).toFloat()
    return s * s
}

/** The glass clips both reflected ribbons. Its rim, the touch areas and the icons stay still. */
internal fun Modifier.dockFlow(dark: Boolean, motion: HomeMotion?): Modifier {
    if (motion == null) return this
    return drawWithCache {
        val tint = if (dark) NightAccent else Color(0xff1070e0)
        val tip = if (dark) NightAmount else Color(0xff38bdf8)
        val width = 64.dp.toPx()
        val ribbon = Brush.linearGradient(
            0f to tint.copy(0f), .34f to tint.copy(.36f), .61f to tip, .79f to tip.copy(.4f), 1f to tint.copy(0f),
            start = Offset(width * .15f, 0f), end = Offset(width * .85f, size.height * .28f),
        )
        val stroke = Stroke(3.dp.toPx())
        onDrawBehind {
            val t = motion.ribbons
            if (t < 0f) return@onDrawBehind
            drawRoundRect(tint, cornerRadius = CornerRadius(size.height / 2), style = stroke,
                alpha = crest(t, .16f, .32f) * if (dark) .55f else .33f)
            for (echo in 0..1) {
                val p = (t - .16f - .12f * echo) / .4f
                if (p !in 0f..1f) continue
                val stretch = .75f + .15f * p + .425f * (1 - abs(2 * p - 1))
                val offset = (8 + 65 * p).dp.toPx()
                val peak = if (dark) .38f else .26f
                val alpha = sin(PI * p).toFloat() * peak * if (echo == 0) 1f else .48f
                for (side in -1..1 step 2) {
                    withTransform({
                        translate(center.x + side * offset, 0f)
                        scale(side * stretch, 1f, Offset.Zero)
                        translate(-width / 2, 0f)
                    }) {
                        drawRect(ribbon, Offset(-width, 0f), Size(3 * width, size.height), alpha = alpha)
                    }
                }
            }
        }
    }
}
