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
    val haze = if (dark) Color(0xFF1C5797) else Color(0xFF92CCFF)
    val sky = Brush.radialGradient(
        0f to haze,
        .62f to if (dark) Color(0xFF15335D) else Color(0xFFD5ECFF),
        1f to if (dark) Color(0xFF0C182A) else Color(0xFFF4F8FF),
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
    val fill = when {
        floating && dark -> listOf(Color(0xFF244B72), Color(0xFF132942), Color(0xFF193753))
        floating -> listOf(Color(0xFFFFFFFF), Color(0xFFE4F1FF), Color(0xFFF9FCFF))
        dark -> listOf(Color(0xFF225386), Color(0xFF132D4D), Color(0xFF10243F))
        else -> listOf(Color(0xFFC6E9FF), Color(0xFFF0F9FF), Color(0xFFFAFDFF))
    }
    val base = Brush.linearGradient(fill, start = Offset(size.width, 0f),
        end = Offset(size.width * .73f, size.height))
    val shine = reflection(dark)
    val edge = glassEdge(dark)
    val corner = CornerRadius(radius.toPx())
    val stroke = Stroke(3.dp.toPx())
    onDrawBehind {
        drawRect(base)
        drawRect(shine)
        drawRoundRect(edge, cornerRadius = corner, style = stroke)
    }
}

private fun reflection(dark: Boolean): Brush {
    val light = if (dark) Color(0x2DAFD9FF) else Color(0xA6FFFFFF)
    val clear = light.copy(alpha = 0f)
    return Brush.linearGradient(0f to light, .33f to clear, .54f to clear,
        .76f to light.copy(alpha = light.alpha * .52f), 1f to clear)
}

internal fun glassEdge(dark: Boolean): Brush {
    val bright = if (dark) Color(0xB6D6EFFF) else Color.White
    val dim = if (dark) Color(0x286CA3D9) else Color(0x5782BDF5)
    return Brush.linearGradient(0f to bright, .33f to dim, .52f to bright.copy(alpha = .52f),
        .78f to dim, 1f to bright)
}

internal fun Modifier.sheetLight(dark: Boolean, details: Boolean) = drawWithCache {
    val glow = if (dark) Color(0xA52D6391) else Color(0xBFBCDEFF)
    val height = minOf(size.height, if (details) 270.dp.toPx() else 200.dp.toPx())
    val skew = minOf(size.width * .11f, height * .24f)
    val light = Brush.linearGradient(
        listOf(glow, glow.copy(alpha = 0f)),
        start = Offset(size.width * .94f, 0f), end = Offset(size.width * .94f - skew, height * .8f),
    )
    val shine = if (details) reflection(dark) else null
    val radius = CornerRadius(GastaSize.sheetRadius.toPx())
    val edge = glassEdge(dark)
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
