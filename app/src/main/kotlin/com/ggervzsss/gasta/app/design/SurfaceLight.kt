package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.settings.*

internal fun Palette.skyStops(): Array<Pair<Float, Color>> {
    val original = look.gradient == GradientColor.Blue || blue && look.gradient == GradientColor.Accent
    val soft = original && look.sky == Sky.Soft && !options.black && !options.contrast
    val custom = look.gradient == GradientColor.Custom
    val strength = look.intensity / 100f * when {
        options.contrast -> .24f
        custom -> if (night) .35f else .30f
        else -> 1f
    }
    // Retain the shipped Azure endpoints at its initial setting.
    val midHaze = if (night) Color(0xff182a40) else Color(0xff92ccff)
    val haze = if (soft) {
        if (look.intensity <= 42) lerp(background, midHaze, look.intensity / 42f)
        else lerp(midHaze, sky, (look.intensity - 42) / 58f)
    } else lerp(background, sky, strength)
    val middle = if (soft) {
        val mid = if (night) Color(0xff111d2d) else Color(0xffd5ecff)
        if (look.intensity <= 42) lerp(background, mid, look.intensity / 42f)
        else lerp(mid, lerp(background, sky, .38f), (look.intensity - 42) / 58f)
    } else lerp(background, haze, .38f)
    return arrayOf(0f to haze, .62f to middle, 1f to background)
}

@Composable
internal fun Modifier.homeSky(list: LazyListState? = null): Modifier {
    val palette = LocalPalette.current
    if (palette.look.sky == Sky.Plain || palette.look.intensity == 0) return this
    return drawWithCache {
        val height = if (list == null) size.height else minOf(size.height * .46f, 420.dp.toPx())
        val area = Size(size.width, height)
        val sky = Brush.radialGradient(*palette.skyStops(), center = Offset(size.width * .89f, 0f),
            radius = maxOf(1f, height))
        val fade = 120.dp.toPx()
        onDrawBehind {
            val alpha = when (list?.firstVisibleItemIndex) {
                null, 0 -> 1f
                1 -> (1f - list.firstVisibleItemScrollOffset / fade).coerceAtLeast(0f)
                else -> 0f
            }
            if (alpha > 0f) drawRect(sky, size = area, alpha = alpha)
        }
    }
}

internal val Palette.glassy get() = when (cards) {
    Cards.Classic, Cards.Glass -> true
    Cards.Adaptive -> !night
    else -> false
}

internal fun Palette.cardLight(): Color {
    if (blue && !night) return Color(0xffc6e9ff)
    if (blue && night && cards == Cards.Classic) return Color(0xff225386)
    return lerp(plate, accent, if (cards == Cards.Classic) .21f else .095f)
}

// Static highlights avoid sampling the list or animating every card.
@Composable
internal fun Modifier.glassPanel(dark: Boolean, radius: Dp, floating: Boolean = false): Modifier {
    val palette = LocalPalette.current
    return drawWithCache {
        val corner = CornerRadius((if (floating) radius else palette.radius).toPx())
        if (!palette.glassy) {
            val stroke = Stroke(2.dp.toPx())
            val edge = when {
                palette.options.contrast -> palette.line
                dark -> Color(0x1F9DBDE3)
                else -> palette.line
            }
            return@drawWithCache onDrawBehind {
                drawRect(if (floating) palette.scheme.surfaceContainerLowest else palette.plate)
                if (floating || palette.cards != Cards.Flat) drawRoundRect(edge, cornerRadius = corner, style = stroke)
            }
        }
        val base = when {
            !palette.blue -> listOf(palette.cardLight(), palette.plate, palette.plate)
            dark -> listOf(palette.cardLight(), Color(0xff132d4d), Color(0xff10243f))
            floating -> listOf(Color.White, Color(0xFFE4F1FF), Color(0xFFF9FCFF))
            else -> listOf(palette.cardLight(), Color(0xFFF0F9FF), Color(0xFFFAFDFF))
        }
        val fill = Brush.linearGradient(base, Offset(size.width, 0f), Offset(size.width * .73f, size.height))
        val shine = reflection(dark)
        val edge = palette.glassEdge()
        val stroke = Stroke(if (palette.cards == Cards.Glass) 1.dp.toPx() else 3.dp.toPx())
        onDrawBehind {
            drawRect(fill)
            drawRect(shine)
            drawRoundRect(edge, cornerRadius = corner, style = stroke)
        }
    }
}

private fun reflection(dark: Boolean): Brush {
    val light = if (dark) Color(0x20C6EAFF) else Color(0xA6FFFFFF)
    val clear = light.copy(alpha = 0f)
    return Brush.linearGradient(0f to light, .33f to clear, .54f to clear,
        .76f to light.copy(alpha = light.alpha * .52f), 1f to clear)
}

internal fun Palette.glassEdge(): Brush {
    val bright = if (night) Color(0xA6C6EAFF) else Color.White
    val dim = if (blue) Color(0x5782BDF5) else accent.copy(alpha = .32f)
    return Brush.linearGradient(0f to bright, .33f to dim, .52f to bright.copy(alpha = .52f),
        .78f to dim, 1f to bright)
}

@Composable
internal fun Modifier.sheetLight(dark: Boolean, details: Boolean): Modifier {
    val palette = LocalPalette.current
    if (!palette.glassy) return this
    return drawWithCache {
        val glow = if (palette.blue && !dark) Color(0xBFBCDEFF) else palette.cardLight().copy(alpha = .8f)
        val height = minOf(size.height, if (details) 270.dp.toPx() else 200.dp.toPx())
        val skew = minOf(size.width * .11f, height * .24f)
        val light = Brush.linearGradient(listOf(glow, glow.copy(alpha = 0f)),
            Offset(size.width * .94f, 0f), Offset(size.width * .94f - skew, height * .8f))
        val shine = if (details) reflection(dark) else null
        val radius = CornerRadius(GastaSize.sheetRadius.toPx())
        val edge = palette.glassEdge()
        val stroke = Stroke(3.dp.toPx())
        val bounds = Size(size.width, size.height + radius.y)
        val area = Size(size.width, height)
        onDrawBehind {
            drawRect(light, size = area)
            if (shine != null) drawRect(shine)
            drawRoundRect(edge, size = bounds, cornerRadius = radius, style = stroke)
        }
    }
}
