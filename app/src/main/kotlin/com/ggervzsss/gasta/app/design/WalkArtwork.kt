package com.ggervzsss.gasta.app.design

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.abs
import kotlin.math.cos

/** Coordinates relative to the feet. The shower stays in the header's space while the bird moves. */
internal class WalkArtwork {
    private val gold = Color(0xffffc834)
    private val edge = Color(0xff99540a)
    private val navy = Color(0xff063f9e)
    private val sky = Color(0xff93dfff)
    private val peso = shape("M-2 4.4V-4H.7C4.7 -4 4.7 1.3 .7 1.3H-2M-3.9 -2.5H4.3 M-3.9 -.6H4.3")
    private val coinFace = light(-3f, -5f, 14f, 0xfffffebe, 0xffffd43b, 0xffffa411)
    private val coinLine = line(1.25f)
    private val shine = shape("M0 -6 Q.5 -.6 5 0 Q.5 .6 0 6 Q-.5 .6 -5 0 Q-.5 -.6 0 -6Z")
    private val hook = shape("M0 -4V4C0 13 12 12 12 4")
    private val handle = line(5.3f)
    private val trim = line(3.1f)
    private val seam = line(1.6f)
    private val inside = shape("M-59 32 Q-33 48 0 36 Q32 46 59 32 Q0 -21 -59 32Z")
    private val cover = shape("M-59 32C-53 12 -27 0 0 0C27 0 53 12 59 32Q46 24 31 32Q0 22 -31 32Q-46 24 -59 32Z")
    private val panel = shape("M0 0Q-25 3 -31 32Q0 22 31 32Q25 3 0 0Z")
    private val gloss = shape("M-42 15Q-34 8 -19 6Q-30 9 -36 15Z M-19 14Q-15 7 -4 4Q-12 8 -14 14Z")
    private val fabric = Brush.verticalGradient(listOf(Color(0xff41edff), Color(0xff0aa1ff), Color(0xff0360db)), 0f, 33f)
    private val blue = Brush.verticalGradient(listOf(Color(0xff66dafa), Color(0xff1998ff), Color(0xff0050c9)), 0f, 32f)
    private val tips = intArrayOf(-59, -31, 31, 59)
    private val drops = intArrayOf(670, 1110, 1410, 1780, 2050, 2320, 2450, 2780, 3020, 3170, 3420, 3660, 3920, 4190, 4450, 4710)
    private val positions = floatArrayOf(.65f, .96f, .48f, 1f, .43f, .96f, .27f, .83f, .15f, .68f, .01f, .54f, .025f, .5f, .34f, .59f)
    private val impacts = intArrayOf(1890, 2220, 2660, 2950, 3300, 3720, 3990, 4350, 4630)
    private val offsets = intArrayOf(-26, 19, -7, -37, 26, 28, -24, 14, 37)
    private val route = BirdWalk(WalkKind.Shower)
    private val centers = FloatArray(impacts.size) { route.returnPosition(impacts[it].toFloat()) }

    fun DrawScope.draw(p: BirdPose, effects: WalkEffects, width: Float, dark: Boolean) {
        translate(120f, 227f) {
            scale(1f / .343f, 1f / .343f, Offset.Zero) {
                val lane = width * .343f
                effects.coinTime?.let { time ->
                    val jump = time.ease(0, 690)
                    val x = (effects.stop - p.travel) * lane + 35 + 24 * jump
                    val y = -9 - 108 * jump * (1 - jump)
                    coin(x, y, .83f * (time.ease(-1530, -1140) - time.ease(310, 700)), .24f + 9 * jump)
                    sparkle(x - 4, y - 6, time.pulse(-1350, -690) + time.pulse(150, 670))
                }
                effects.rainTime?.let { time ->
                    shower(time, lane, p.travel)
                    if (effects.raised > 0f) umbrella(p, effects, time, dark)
                }
            }
        }
    }

    private fun DrawScope.coin(x: Float, y: Float, radius: Float, spin: Float) {
        if (radius <= 0f) return
        translate(x, y) {
            scale(radius, radius, Offset.Zero) {
                val face = .07f + .93f * abs(cos(spin))
                val half = 8f * face + 1.25f
                drawOval(edge, Offset(1 - half, -9f), Size(2 * half, 18f))
                scale(face, 1f, Offset.Zero) {
                    drawCircle(coinFace, 8.45f, Offset.Zero)
                    drawCircle(edge, 8.45f, Offset.Zero, style = coinLine)
                    drawCircle(Color(0xffed8f11), 6.5f, Offset.Zero, style = coinLine)
                    drawPath(peso, edge, style = seam)
                }
            }
        }
    }

    private fun DrawScope.sparkle(x: Float, y: Float, amount: Float) {
        if (amount <= 0f) return
        translate(x, y) {
            scale(amount, amount, Offset.Zero) {
                drawPath(shine, gold, style = coinLine)
                drawPath(shine, Color.White)
            }
        }
    }

    private fun DrawScope.shower(time: Float, lane: Float, travel: Float) {
        for (i in drops.indices) {
            val d = time - drops[i]
            if (d !in -560f..490f) continue
            val fall = (1 + d / 560).coerceAtMost(1f)
            val bounce = (d / 360).coerceIn(0f, 1f)
            val x = (positions[i] - travel) * lane + (if (i % 2 == 0) -1 else 1) * (12 * (fall - 1) + 25 * bounce)
            val y = -159 + 151 * fall * fall - 84 * bounce * (1 - bounce)
            coin(x, y, (1 - d.ease(270, 490)) * (1 - .11f * (i % 3)), .008f * d + i * 3.45f)
        }
        for (i in impacts.indices) {
            val d = time - impacts[i]
            if (d !in -360f..605f) continue
            val off = offsets[i]
            val hitX = (centers[i] - travel) * lane + 5 + off
            val hitY = -126 + .0073f * off * off
            val u = d / 1000
            val x = hitX + u * when {
                d < 0 -> 16
                off < 0 -> -240
                else -> 120
            }
            val y = hitY + if (d < 0) 175 * u + 172 * u * u else -134 * u + 493 * u * u
            coin(x, y, .84f * (1 - d.ease(410, 605)), 9 * u + i * 2.17f)
            sparkle(hitX, hitY - 30 * u, d.pulse(0, 200))
        }
    }

    private fun DrawScope.umbrella(p: BirdPose, effects: WalkEffects, time: Float, dark: Boolean) {
        val h = effects.raised
        val w = effects.open
        var bounce = 0f
        for (hit in impacts) bounce += time.pulse(hit, hit + 160)
        val stretch = w + .055f * time.pulse(1750, 1900) - .026f * time.pulse(1900, 2060)
        val rim = if (dark) sky else navy
        translate(26f, -32f - p.bob * .343f) {
            rotate(6 - 19 * w + 57 * (1 - h) + .66f * p.step, Offset.Zero) {
                scale(h, h, Offset.Zero) {
                    drawLine(navy, Offset.Zero, Offset(0f, -90f), 3.8f)
                    drawLine(sky, Offset.Zero, Offset(0f, -90f), 1.8f)
                    drawPath(hook, edge, style = handle)
                    drawPath(hook, gold, style = trim)
                    translate(0f, -89f + 1.5f * bounce) {
                        rotate(15 * w - 6, Offset.Zero) {
                            drawLine(navy, Offset.Zero, Offset(0f, -5f), 3f)
                            drawCircle(gold, 3.2f, Offset(0f, -5f))
                            drawCircle(edge, 3.2f, Offset(0f, -5f), style = coinLine)
                            scale(.105f + .895f * stretch, 1.52f - .52f * stretch - .05f * bounce, Offset.Zero) {
                                drawPath(inside, navy)
                                drawPath(inside, rim, style = seam)
                                drawPath(cover, fabric)
                                drawPath(cover, rim, style = seam)
                                drawPath(panel, blue)
                                drawPath(panel, rim, style = coinLine)
                                drawPath(gloss, Color.White, alpha = .72f)
                                for (x in tips) drawCircle(gold, 2f, Offset(x.toFloat(), 32f))
                            }
                        }
                    }
                }
            }
        }
    }
}
