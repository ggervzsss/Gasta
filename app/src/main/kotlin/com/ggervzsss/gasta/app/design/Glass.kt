package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.background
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

// Elevation also darkens the interior when the surface is translucent.
internal fun Modifier.dockGlass(dark: Boolean): Modifier =
    clip(CircleShape)
        .background(dockTint(dark))
        .border(1.dp, if (dark) Color(0x3BAECAE8) else Color(0x3D3A679A), CircleShape)

/** Only replay the patch under the dock. Keep controls and their press effects sharp. */
@Composable
internal fun Modifier.frostUnderDock(background: Color, dark: Boolean): Modifier {
    val list = rememberGraphicsLayer()
    val frost = rememberGraphicsLayer()
    return drawWithCache {
        val width = minOf(size.width, GastaSize.dockWidth.toPx())
        val height = GastaSize.dockHeight.toPx()
        val left = (size.width - width) / 2
        val top = size.height - height - GastaSize.dockInset.toPx()
        val bounds = Rect(left, top, left + width, top + height)
        val shape = Path().apply { addRoundRect(RoundRect(bounds, CornerRadius(height / 2))) }
        val blur = 3.6.dp.toPx()
        frost.renderEffect = BlurEffect(blur, blur, TileMode.Clamp)
        val crop = IntSize(width.toInt(), height.toInt())
        onDrawWithContent {
            list.record { this@onDrawWithContent.drawContent() }
            drawLayer(list)
            frost.record(size = crop) {
                drawRect(background)
                translate(-left, -top) { drawLayer(list) }
                // Keep pale transaction text from washing out the white icons.
                if (dark) drawRect(background, alpha = .29f)
            }
            clipPath(shape) { translate(left, top) { drawLayer(frost) } }
        }
    }
}
