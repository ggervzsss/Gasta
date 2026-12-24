package com.ggervzsss.gasta.app.launch

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import androidx.core.graphics.createBitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.roundToInt
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.LocalIllustrations
import kotlin.math.cos
import kotlin.math.sin

@Composable
// Layer bounds are in the flight's 400 × 836 coordinate space, independent of the XML preview size.
internal fun sprite(@DrawableRes id: Int, width: Int, height: Int, x: Int = 0, y: Int = 0): Sprite {
    val art = requireNotNull(LocalIllustrations.current)
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    return remember(art, id, density, width, height, x, y) {
        // These temporary layers only live for the flight. Render once with the platform
        // vector implementation, keeping the same resolution through every rotation.
        val drawable = art.drawable(id)
        val pixels = density.coerceAtMost(2.5f)
        val bitmap = createBitmap((width * pixels).roundToInt(), (height * pixels).roundToInt())
        drawable.setBounds(0, 0, bitmap.width, bitmap.height)
        drawable.draw(Canvas(bitmap))
        bitmap.prepareToDraw()
        Sprite(bitmap.asImageBitmap(), 1f / pixels, x.toFloat(), y.toFloat())
    }
}

internal class Sprite(
    private val image: ImageBitmap, private val scale: Float, private val left: Float, private val top: Float,
) {
    fun draw(scope: DrawScope, alpha: Float = 1f) = with(scope) {
        if (alpha > 0f) withTransform({
            translate(left, top)
            scale(scale, scale, Offset.Zero)
        }) {
            drawImage(image, alpha = alpha.coerceAtMost(1f))
        }
    }
}

@Composable
internal fun skyline(dark: Boolean) = Skyline(
    if (dark) sprite(R.drawable.art_flight_stars, 400, 500) else null,
    sprite(R.drawable.art_flight_sun, 92, 92, 240, 70),
    sprite(R.drawable.art_flight_cloud, 152, 60, -2, -58),
    sprite(R.drawable.art_flight_spark, 400, 475),
    sprite(R.drawable.art_flight_city, 400, 396, 0, 440),
    sprite(R.drawable.art_flight_water, 400, 156, 0, 680),
    sprite(R.drawable.art_flight_jeep, 106, 50, -30, -26),
    sprite(R.drawable.art_flight_palm, 76, 218, -70),
    sprite(R.drawable.art_flight_fronds, 218, 190, -108, -94),
    sprite(R.drawable.art_flight_leaves, 190, 172, -3, -166),
)

internal class Skyline(
    private val stars: Sprite?, private val sun: Sprite, private val cloud: Sprite,
    private val spark: Sprite, private val city: Sprite, private val water: Sprite,
    private val jeep: Sprite, private val palm: Sprite, private val fronds: Sprite, private val leaves: Sprite,
) {
    private val stroke = Stroke(2.7f, cap = StrokeCap.Round)
    private val flock = Path().apply {
        moveTo(-16f, -5f)
        quadraticTo(-4f, -6f, 0f, 3f)
        quadraticTo(6f, -9f, 17f, -8f)
    }

    fun draw(scope: DrawScope, t: Float) = with(scope) {
        stars?.draw(this)
        translate(7 * (1 - t / 2.2f), 30 * (1 - step(t, 0f, 1.7f))) { sun.draw(this) }
        fun breeze(x: Float, y: Float, s: Float, speed: Float) {
            withTransform({
                translate(x + (1 - t) * speed * s, y)
                scale(s, s, Offset.Zero)
            }) { cloud.draw(this) }
        }
        breeze(-47f, 157f, .98f, 18f)
        breeze(267f, 160f, .79f, 11f)
        breeze(352f, 309f, .92f, 20f)
        breeze(-80f, 352f, 1.08f, 13f)
        breeze(310f, 457f, 1.02f, 9f)
        breeze(-5f, 422f, .65f, 21f)
        spark.draw(this, .69f + .31f * cos(t * 5.2f))
        city.draw(this)
        translate(7 * sin(t * 2.7f)) { water.draw(this) }
        translate(38 + t * 139, 635 + .75f * cos(28 * t)) { jeep.draw(this) }
        tree(23f, 514f, .85f, t, 0)
        tree(389f, 489f, -1f, t, 1)
        tree(352f, 557f, -.58f, t, 2)
        withTransform({ translate(-22f, 847f); scale(1.15f, 1.15f, Offset.Zero)
            rotate(4.2f * sin(t * 4.1f), Offset.Zero) }) { leaves.draw(this) }
        withTransform({ translate(422f, 877f); scale(-1.32f, 1.32f, Offset.Zero)
            rotate(4.2f * sin(t * 4.1f + 2.3f), Offset.Zero) }) { leaves.draw(this) }
        translate(117 + 47 * t, 116 + 6 * sin(2 * t)) {
            if (t < 1.62f) {
                distantBird(0f, 0f, .91f, t, 0)
                distantBird(-35f, 16f, .69f, t, 1)
                distantBird(-51f, -9f, .58f, t, 2)
            }
        }
    }

    private fun DrawScope.tree(x: Float, y: Float, s: Float, t: Float, index: Int) {
        withTransform({ translate(x, y); scale(s, kotlin.math.abs(s), Offset.Zero) }) {
            palm.draw(this)
            rotate(5.5f * sin(t * 3.5f + index * .8f), Offset.Zero) { fronds.draw(this) }
        }
    }

    private fun DrawScope.distantBird(x: Float, y: Float, s: Float, t: Float, index: Int) {
        withTransform({
            translate(x, y)
            scale(s, s * (.76f + .48f * sin(10 * t + 2 * index)), Offset.Zero)
        }) {
            drawPath(flock, if (stars != null) Color(0xFFB6DBFF) else Color(0xFF478FD3),
                alpha = 1f - step(t, 1.38f, 1.62f), style = stroke)
        }
    }
}
