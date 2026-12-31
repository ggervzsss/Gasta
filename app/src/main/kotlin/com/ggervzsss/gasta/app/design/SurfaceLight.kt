package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Paint above the page background and below the scrolling content, including the status bar.
internal fun Modifier.homeSky(dark: Boolean, list: LazyListState) = drawWithCache {
    val height = minOf(size.height * .46f, 420.dp.toPx())
    val area = Size(size.width, height)
    val haze = if (dark) Color(0xFF182A40) else Color(0xFF92CCFF)
    val sky = Brush.radialGradient(
        0f to haze,
        .62f to if (dark) Color(0xFF111D2D) else Color(0xFFD5ECFF),
        1f to if (dark) NightBackground else Color(0xFFF4F8FF),
        center = Offset(size.width * .89f, 0f), radius = maxOf(1f, height),
    )
    val fade = 120.dp.toPx()
    onDrawBehind {
        // Keep scrolled transactions on a plain background without recomposing the list.
        val alpha = when (list.firstVisibleItemIndex) {
            0 -> 1f
            1 -> (1f - list.firstVisibleItemScrollOffset / fade).coerceAtLeast(0f)
            else -> 0f
        }
        if (alpha > 0f) drawRect(sky, size = area, alpha = alpha)
    }
}

// The parent Surface clips the corners. These static highlights need no screen capture,
// blur layer or animation clock. An opaque base also hides the inside of the elevation shadow.
internal fun Modifier.glassPanel(dark: Boolean, radius: Dp, floating: Boolean = false) = drawWithCache {
    val corner = CornerRadius(radius.toPx())
    if (dark) {
        // The parent clips the outer half of the stroke, leaving a 1 dp hairline.
        val stroke = Stroke(2.dp.toPx())
        return@drawWithCache onDrawBehind {
            drawRect(NightCard)
            drawRoundRect(Color(0x1F9DBDE3), cornerRadius = corner, style = stroke)
        }
    }
    val fill = if (floating) listOf(Color.White, Color(0xFFE4F1FF), Color(0xFFF9FCFF))
        else listOf(Color(0xFFC6E9FF), Color(0xFFF0F9FF), Color(0xFFFAFDFF))
    val base = Brush.linearGradient(fill, start = Offset(size.width, 0f),
        end = Offset(size.width * .73f, size.height))
    val shine = reflection()
    val edge = glassEdge()
    val stroke = Stroke(3.dp.toPx())
    onDrawBehind {
        drawRect(base)
        drawRect(shine)
        drawRoundRect(edge, cornerRadius = corner, style = stroke)
    }
}

private fun reflection(): Brush {
    val light = Color(0xA6FFFFFF)
    val clear = light.copy(alpha = 0f)
    return Brush.linearGradient(0f to light, .33f to clear, .54f to clear,
        .76f to light.copy(alpha = light.alpha * .52f), 1f to clear)
}

private fun glassEdge(): Brush {
    val bright = Color.White
    val dim = Color(0x5782BDF5)
    return Brush.linearGradient(0f to bright, .33f to dim, .52f to bright.copy(alpha = .52f),
        .78f to dim, 1f to bright)
}

internal fun Modifier.sheetLight(dark: Boolean, details: Boolean) = if (dark) this else drawWithCache {
    val glow = Color(0xBFBCDEFF)
    val height = minOf(size.height, if (details) 270.dp.toPx() else 200.dp.toPx())
    val skew = minOf(size.width * .11f, height * .24f)
    val light = Brush.linearGradient(
        listOf(glow, glow.copy(alpha = 0f)),
        start = Offset(size.width * .94f, 0f), end = Offset(size.width * .94f - skew, height * .8f),
    )
    val shine = if (details) reflection() else null
    val radius = CornerRadius(GastaSize.sheetRadius.toPx())
    val edge = glassEdge()
    val stroke = Stroke(3.dp.toPx())
    // Bottom corners extend beyond the visible sheet so the rim ends at the system inset.
    val bounds = Size(size.width, size.height + radius.y)
    val area = Size(size.width, height)
    onDrawBehind {
        drawRect(light, size = area)
        if (shine != null) drawRect(shine)
        drawRoundRect(edge, size = bounds, cornerRadius = radius, style = stroke)
    }
}
