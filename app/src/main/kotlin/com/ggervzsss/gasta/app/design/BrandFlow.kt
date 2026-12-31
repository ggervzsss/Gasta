package com.ggervzsss.gasta.app.design

import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import kotlin.math.PI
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
