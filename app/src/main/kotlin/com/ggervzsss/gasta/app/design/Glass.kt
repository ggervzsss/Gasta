package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.ggervzsss.gasta.app.settings.*
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

internal fun dockTint(dark: Boolean) = if (dark) Color(0x26638DB6) else Color(0x26A3CAF1)

internal val Palette.opaqueDock get() = reducedGlass || look.dock.style == Dock.Solid

internal val Palette.classicGlass get() = look.dock.style == Dock.Classic && !opaqueDock
internal val Palette.flowingDock get() = classicGlass && look.dock.shine && !options.reduced
private val Palette.originalBlue get() = look.dock.tint == Tint.Blue || (look.dock.tint == Tint.Theme && blue)
internal val Palette.dockAccent get() = when {
    look.dock.tint == Tint.Neutral -> muted
    !originalBlue -> accent
    night -> NightAccent
    else -> Color(0xff1070e0)
}
internal val Palette.dockLight get() = when {
    !originalBlue -> lerp(dockAccent, Color.White, .42f)
    night -> NightAmount
    else -> Color(0xff38bdf8)
}

internal fun Palette.dockFill(dark: Boolean): Color {
    if (opaqueDock) return scheme.surfaceContainerLowest
    val dock = look.dock
    val tint = when {
        dock.tint == Tint.Neutral -> if (dark) Color(0xff465161) else Color(0xffe4edf4)
        classicGlass && originalBlue -> if (dark) Color(0xff173a5f) else Color(0xffdcefff)
        classicGlass -> lerp(plate, accent, if (dark) .23f else .13f)
        originalBlue -> dockTint(dark)
        else -> lerp(plate, accent, .5f)
    }
    val overlay = tint.copy(alpha = dock.opacity / 100f)
    // With no blur, text scrolling behind the dock would compete with the controls.
    return if (dock.blur == Frost.Off) overlay.compositeOver(background) else overlay
}

@Composable
internal fun Modifier.dockGlass(dark: Boolean): Modifier {
    val palette = LocalPalette.current
    val dock = palette.look.dock
    val edge = if (dark) Color(0x3BAECAE8) else Color(0x3D3A679A)
    val stroke = when {
        palette.options.contrast -> Modifier.border(1.dp, palette.line, CircleShape)
        dock.edge == Edge.Reflective -> Modifier.border(1.5.dp, palette.glassEdge(), CircleShape)
        dock.edge == Edge.Subtle -> Modifier.border(1.dp, edge, CircleShape)
        else -> Modifier
    }
    // Keep shadow pigment out of the translucent center, even over a white list.
    val shadow = if (!dock.shadow) this else drawWithCache {
        val half = size.height / 2
        val center = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(half))) }
        onDrawBehind {
            clipPath(center, ClipOp.Difference) {
                for (i in 1..8) {
                    val radius = i.dp.toPx()
                    drawRoundRect(Color(0x05071529), Offset(-radius, 4.dp.toPx() - radius),
                        Size(size.width + 2 * radius, size.height + 2 * radius), CornerRadius(half + radius))
                }
            }
        }
    }
    val base = shadow.clip(CircleShape).background(palette.dockFill(dark))
    if (palette.classicGlass && dock.shine) return base.classicHighlights(palette).then(stroke)
    val light = if (dark) Color(0x33c6eaff) else Color(0x88ffffff)
    return if (dock.shine && !palette.opaqueDock) base.background(
        Brush.linearGradient(listOf(light, Color.Transparent, light))).then(stroke) else base.then(stroke)
}

private fun Modifier.classicHighlights(palette: Palette) = drawWithCache {
    val dark = palette.night
    val radius = CornerRadius(size.height / 2)
    val edge = if (dark) Color(0xCCEBF8FF) else Color.White
    val dim = palette.dockAccent.copy(alpha = if (dark) .18f else .22f)
    val highlight = if (dark) palette.dockAccent.copy(alpha = .26f) else Color(0x6AFFFFFF)
    val light = Brush.linearGradient(
        listOf(highlight, Color.Transparent, highlight),
        start = Offset(size.width * 0.15f, 0f), end = Offset(size.width * 0.85f, size.height),
    )
    val inset = Brush.verticalGradient(
        0f to edge.copy(alpha = if (dark) .33f else .86f),
        .12f to Color.Transparent, .76f to Color.Transparent,
        .95f to dim, 1f to highlight,
    )
    val halo = Brush.horizontalGradient(
        listOf(edge.copy(.18f), Color.Transparent, edge.copy(.08f), Color.Transparent, edge.copy(.18f)))
    onDrawBehind {
        drawRoundRect(halo, cornerRadius = radius)
        drawRoundRect(light, cornerRadius = radius)
        drawRoundRect(inset, cornerRadius = radius)
    }
}

/** Only replay the patch under the dock. Keep controls and their press effects sharp. */
@Composable
internal fun Modifier.frostUnderDock(background: Color, dark: Boolean): Modifier {
    val palette = LocalPalette.current
    val radius = palette.look.dock.blur.radius
    if (palette.opaqueDock || radius == 0f) return this
    val list = rememberGraphicsLayer()
    val frost = rememberGraphicsLayer()
    return drawWithCache {
        val width = minOf(size.width, GastaSize.dockWidth.toPx())
        val height = GastaSize.dockHeight.toPx()
        val left = (size.width - width) / 2
        val top = size.height - height - GastaSize.dockInset.toPx()
        val bounds = Rect(left, top, left + width, top + height)
        val shape = Path().apply { addRoundRect(RoundRect(bounds, CornerRadius(height / 2))) }
        val blur = radius.dp.toPx()
        frost.renderEffect = BlurEffect(blur, blur, TileMode.Clamp)
        val crop = IntSize(width.toInt(), height.toInt())
        onDrawWithContent {
            list.record { this@onDrawWithContent.drawContent() }
            drawLayer(list)
            frost.record(size = crop) {
                drawRect(background)
                translate(-left, -top) { drawLayer(list) }
                // Keep pale transaction text from washing out the white icons.
                if (dark && !palette.classicGlass) drawRect(background, alpha = .29f)
            }
            clipPath(shape) { translate(left, top) { drawLayer(frost) } }
        }
    }
}
