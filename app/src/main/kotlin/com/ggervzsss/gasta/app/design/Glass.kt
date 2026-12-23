package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Limit compositing to the small dock. Cache its rim and reflected light across press animations. */
internal fun Modifier.dockGlass(dark: Boolean): Modifier =
    shadow(7.dp, CircleShape, clip = false, ambientColor = Color(0xFF0A3056), spotColor = Color(0xFF032143))
        .clip(CircleShape)
        .drawWithCache {
            val radius = CornerRadius(size.height / 2)
            val edge = if (dark) Color(0xCCEBF8FF) else Color.White
            val dim = if (dark) Color(0x396E98C7) else Color(0x4D6D92B8)
            val tint = if (dark) Color(0x9C142A47) else Color(0x83DBEDFF)
            val highlight = if (dark) Color(0x383F6797) else Color(0x6AFFFFFF)
            val light = Brush.linearGradient(
                listOf(highlight, Color.Transparent, highlight),
                start = Offset(size.width * 0.15f, 0f), end = Offset(size.width * 0.85f, size.height),
            )
            val inset = Brush.verticalGradient(
                0f to edge.copy(alpha = if (dark) .33f else .86f),
                .12f to Color.Transparent, .76f to Color.Transparent,
                .95f to dim, 1f to highlight,
            )
            val rim = Brush.sweepGradient(
                0f to dim, .08f to edge, .22f to dim, .44f to edge,
                .55f to dim, .68f to edge, .88f to edge, 1f to dim,
            )
            val stroke = Stroke(3.dp.toPx())
            val halo = Brush.horizontalGradient(
                listOf(edge.copy(.18f), Color.Transparent, edge.copy(.08f), Color.Transparent, edge.copy(.18f)))
            onDrawBehind {
                drawRoundRect(tint, cornerRadius = radius)
                drawRoundRect(halo, cornerRadius = radius)
                drawRoundRect(light, cornerRadius = radius)
                drawRoundRect(inset, cornerRadius = radius)
                drawRoundRect(rim, cornerRadius = radius, style = stroke)
            }
        }

/** Replay the list display commands only inside the dock. All labels, touch
 * targets and the moving highlights are drawn separately above the frost. */
@Composable
internal fun Modifier.frostUnderDock(background: Color): Modifier {
    val list = rememberGraphicsLayer()
    val frost = rememberGraphicsLayer()
    return drawWithCache {
        val width = minOf(size.width, GastaSize.dockWidth.toPx())
        val height = GastaSize.dockHeight.toPx()
        val left = (size.width - width) / 2
        val top = size.height - height - GastaSize.dockInset.toPx()
        val bounds = Rect(left, top, left + width, top + height)
        val shape = Path().apply { addRoundRect(RoundRect(bounds, CornerRadius(height / 2))) }
        val blur = 2.4.dp.toPx()
        frost.renderEffect = BlurEffect(blur, blur, TileMode.Clamp)
        val crop = IntSize(width.toInt(), height.toInt())
        onDrawWithContent {
            list.record { this@onDrawWithContent.drawContent() }
            drawLayer(list)
            frost.record(size = crop) {
                drawRect(background)
                translate(-left, -top) { drawLayer(list) }
            }
            clipPath(shape) { translate(left, top) { drawLayer(frost) } }
        }
    }
}
