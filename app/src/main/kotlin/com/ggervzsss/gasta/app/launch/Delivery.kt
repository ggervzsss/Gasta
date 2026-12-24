package com.ggervzsss.gasta.app.launch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.*
import com.ggervzsss.gasta.app.R
import kotlin.math.*

internal fun step(t: Float, start: Float, end: Float): Float {
    val x = ((t - start) / (end - start)).coerceIn(0f, 1f)
    return x * x * (3 - 2 * x)
}

private fun mix(a: Float, b: Float, fraction: Float) = a + (b - a) * fraction
private fun arc(start: Float, c1: Float, c2: Float, end: Float, u: Float): Float {
    val v = 1 - u
    return start * v * v * v + 3 * c1 * v * v * u + 3 * c2 * v * u * u + end * u * u * u
}

internal data class Landing(
    val target: Offset, val width: Float, val illustration: Boolean, val perch: Offset,
) {
    val impact = if (illustration) 1.695f else 1.74f
    val drop = if (illustration) target + Offset(-5f, 8f) * (width / 180) else target
    val scale = if (illustration) .49f * width / (180 * .66f) else .78f
}

@Composable
internal fun delivery(dark: Boolean) = Delivery(
    remember(dark) { Wings(dark) },
    sprite(R.drawable.art_flight_strap, 98, 64, -49, -6),
    sprite(R.drawable.art_flight_wallet, 226, 150, -105, -57),
    sprite(R.drawable.art_flight_coin, 70, 70, -35, -35),
    sprite(R.drawable.art_flight_feet, 50, 30, -30, 38),
    sprite(R.drawable.art_flight_tail, 112, 78, -94, -30),
    sprite(R.drawable.art_flight_chest, 142, 122, -65, -62),
    sprite(R.drawable.art_flight_face, 200, 201),
    sprite(R.drawable.art_flight_eye, 42, 50, -21, -25),
)

internal class Delivery(
    private val wings: Wings, private val strap: Sprite, private val wallet: Sprite, private val coin: Sprite,
    private val feet: Sprite, private val tail: Sprite, private val chest: Sprite,
    private val face: Sprite, private val eye: Sprite,
) {
    /** The bag detaches at 1.49 seconds. The bird then follows a separate cubic to the header. */
    fun draw(scope: DrawScope, t: Float, landing: Landing) = with(scope) {
        if (t >= 2.21f) return@with
        val phase = t * PI.toFloat() * 4.1f + .33f
        val u = (t / 1.2f).coerceIn(0f, 1f)
        val approach = (1 - u).pow(3)
        val lift = step(t, 1.11f, 1.49f)
        val flight = step(t, 1.49f, 2.21f)
        val startX = if (landing.illustration) landing.drop.x + 4 * landing.scale else 184f
        val startY = if (landing.illustration) landing.drop.y - 118 * landing.scale - 74 else 352f
        val entering = t < 1.49f
        val x = if (entering) mix(199 - 346 * approach + 8 * sin(3.45f * t - 2.7f), startX, lift)
            else arc(startX, 350f, 256f, landing.perch.x - 4, flight)
        val y = if (entering) mix(395 + 99 * approach - 21 * sin(PI.toFloat() * u) +
            6 * cos(phase - .6f) + 4 * sin(t * 4), startY, lift)
            else arc(startY, 225f, 24f, landing.perch.y + 4, flight)
        val s = if (entering) mix(1 - .25f * approach, landing.scale, lift) else mix(landing.scale, .202f, flight)
        val swing = (23 * approach + 14 * sin(6 * t + .6f) * exp(-.64f * t) + 3 * sin(phase - 1)) * (1 - lift)
        bag(t, landing, x, y, s, swing, startY)
        val bank = sin(PI.toFloat() * ((t - 1.49f) / .72f).coerceIn(0f, 1f))
        val fold = step(t, 2.065f, 2.21f)
        withTransform({ translate(x, y); scale(s, s, Offset.Zero) }) {
            feet.draw(this)
            rotate(-9 * approach + 2.5f * sin(phase - .5f) - 15 * bank, Offset(0f, 46f)) {
                wings.draw(this, phase, fold, far = true)
                rotate(7 * sin(phase - 1.4f), Offset.Zero) { tail.draw(this) }
                chest.draw(this)
                val nod = step(t, 1f, 1.18f) * (1 - step(t, 1.30f, 1.48f))
                withTransform({
                    rotate(3 * sin(phase + .2f) - 4 * sin(3 * t) + 18 * nod - 10 * bank, Offset(34f, -34f))
                    translate(-26f, -103f)
                    scale(.611f, .611f, Offset.Zero)
                }) {
                    face.draw(this)
                    val blink = (1 - .97f * exp(-((t - 1.39f) / .047f).pow(2))).coerceAtLeast(.14f)
                    withTransform({ translate(95f, 124f); scale(1f, blink, Offset.Zero) }) { eye.draw(this) }
                    withTransform({ translate(161f, 121f); scale(.84f, .84f * blink, Offset.Zero) }) { eye.draw(this) }
                }
                wings.draw(this, phase, fold, far = false)
            }
        }
    }

    private fun DrawScope.bag(
        t: Float, landing: Landing, x: Float, y: Float, s: Float, swing: Float, startY: Float,
    ) {
        val alpha = if (landing.illustration) 1 - step(t, 1.87f, 2.025f)
            else 1 - step(t, landing.impact, landing.impact + .085f)
        if (alpha <= 0f) return
        val fall = ((t - 1.49f) / (landing.impact - 1.49f)).coerceIn(0f, 1f)
        val after = max(0f, t - landing.impact)
        val bounce = 7 * sin(min(PI.toFloat(), after * 21)) * exp(-after * 4)
        val release = step(t, 1.49f, 1.70f)
        val progress = step(fall, 0f, 1f)
        val scale = when {
            t < 1.49f -> s
            landing.illustration -> landing.scale
            else -> mix(.78f, landing.width / 146f, progress)
        }
        val bx = when {
            t < 1.49f -> x - 4 * s
            landing.illustration -> landing.drop.x
            else -> mix(184 - 4 * .78f, landing.drop.x, progress)
        }
        val by = when {
            t < 1.49f -> y + 61 * s
            landing.illustration -> startY + 61 * scale + 74 * fall * fall - bounce
            else -> mix(352 + 118 * .78f, landing.drop.y - 2, fall.pow(1.65f)) - 57 * scale
        }
        withTransform({ translate(bx, by); scale(scale, scale, Offset.Zero); rotate(swing, Offset.Zero) }) {
            withTransform({ translate(0f, 52 * release); scale(1f, 1 - .96f * release, Offset.Zero) }) {
                strap.draw(this, alpha)
            }
            withTransform({ translate(0f, 57f); scale(.66f, .66f, Offset.Zero) }) {
                wallet.draw(this, alpha)
                val roll = if (landing.illustration) step(t, 1.58f, 1.86f) else 0f
                val radius = mix(26f, 19 / .49f, roll) / 32
                withTransform({
                    translate(mix(-26f, 45 / .49f, roll), mix(37f, 23 / .49f, roll) - 36 * sin(roll * PI.toFloat()))
                    scale(radius, radius, Offset.Zero)
                }) { coin.draw(this, alpha) }
            }
        }
    }
}
