package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun HeaderBird(modifier: Modifier, motion: HomeMotion?) {
    val bird = remember { PerchedBird() }
    val dark = LocalGastaColors.current.dark
    val greet = if (motion == null) Modifier else Modifier
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
            role = Role.Button, onClick = motion::greet)
        .semantics { contentDescription = "Greet Gasta mascot" }
    Canvas(modifier.size(48.dp).graphicsLayer().then(greet)) {
        scale(size.width / 250, size.height / 250, Offset.Zero) {
            with(bird) { draw(motion?.bird ?: still, dark) }
        }
    }
}

@Composable
internal fun DockBird(label: String, motion: HomeMotion?) {
    val face = remember { BirdFace() }
    val glass = remember {
        Brush.radialGradient(listOf(Color(0xff51cfff), Color(0xff0975ed), Color(0xff063fb9)),
            Offset(75f, 18f), 193f)
    }
    Canvas(Modifier.size(54.dp).semantics { contentDescription = label }) {
        val light = motion?.buttonLight ?: 0f
        scale(size.width / 200, size.height / 200, Offset.Zero) {
            drawCircle(glass, 100f, Offset(100f, 100f))
            if (light > 0) drawCircle(Color(0xff38cfff), 100f, Offset(100f, 100f), alpha = .72f * light)
            val zoom = .91f + .045f * light
            scale(zoom, zoom, Offset(100f, 108f)) {
                with(face) { draw(still, front = true, rim = true) }
            }
        }
    }
}

private val still = BirdPose()
private val ink = Color(0xff082552)
private val ice = Color(0xff9cdeff)
private fun shape(data: String) = PathParser().parsePathString(data).toPath()
private fun light(x: Float, y: Float, radius: Float, vararg colors: Long) =
    Brush.radialGradient(colors.map { Color(it) }, Offset(x, y), radius)
private fun line(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

/** A single sculpted head in a 200-unit square. Project the mask, eyes and bill at
 * increasing depths, narrowing the far eye as the face turns around the skull. */
private class BirdFace {
    private val crown = shape("M45 53 Q23 49 17 26 Q39 34 57 29 Q45 18 44 5 " +
        "C73 20 119 4 153 35 C208 72 210 176 119 188 C43 198 10 158 9 111 Q7 77 45 53Z")
    private val cap = light(70f, 40f, 140f, 0xff73dfff, 0xff168aff, 0xff0754cb, 0xff042d87)
    private val sheen = shape("M29 35 Q51 42 81 32 L59 18 C85 26 122 17 152 49 Q120 26 76 45 Q49 52 29 35")
    private val mask = shape("M18 126 C15 76 62 48 100 89 C138 48 185 76 182 126 " +
        "C180 161 145 186 100 186 C55 186 20 161 18 126Z")
    private val cheeks = light(84f, 90f, 99f, 0xffffffff, 0xffffffff, 0xffe1f3ff, 0xff96c7f4)
    private val eye = light(-4f, -8f, 25f, 0xff235594, 0xff031638, 0xff061434, 0xff267edb)
    private val lid = shape("M-13 0 Q0 12 13 0")
    private val bill = shape("M-19 -2 Q-20 -6 -12 -10 Q0 -17 12 -10 Q20 -6 19 -2 Q0 21 -19 -2Z")
    private val gold = light(-5f, -8f, 23f, 0xffffef92, 0xffffb427, 0xffec6307)
    private val rimStroke = line(3.5f)
    private val lidStroke = line(5f)

    fun DrawScope.draw(pose: BirdPose, front: Boolean, rim: Boolean) {
        val yaw = if (front) 0f else .58f + 1.24f * pose.turn
        drawPath(crown, cap)
        drawPath(sheen, Color.White, alpha = .38f)
        drawPath(crown, if (rim) ice else Color(0xff0749ac), style = rimStroke)
        translate(yaw * 18, pose.down * 6) {
            scale(1f - .14f * kotlin.math.abs(yaw), 1f - .065f * pose.down, Offset(100f, 94f)) {
                drawPath(mask, cheeks)
                translate(yaw * 9, 0f) {
                    for (side in -1..1 step 2) {
                        translate(100f + side * 36, 114f - side * yaw * 2) {
                            val depth = 1f - side * yaw * .13f
                            scale(depth, depth, Offset.Zero) { drawEye(pose) }
                        }
                    }
                    translate(100f + yaw * 6, 138f + 2 * pose.down) {
                        drawOval(ink.copy(.18f), Offset(-17f, 0f), Size(34f, 17f))
                        drawOval(Color(0xff773414), Offset(-14f, -5f), Size(28f, 18f + pose.chirp * 8))
                        translate(0f, -pose.chirp * 4) {
                            drawPath(bill, gold)
                            drawPath(bill, Color(0xff9b4c0d), style = rimStroke)
                        }
                    }
                }
            }
        }
    }

    private fun DrawScope.drawEye(pose: BirdPose) {
        if (pose.blink > .78f) {
            drawPath(lid, ink, style = lidStroke)
            return
        }
        translate(pose.gaze * 6, pose.down * 6) {
            scale(1f, 1 - pose.blink, Offset.Zero) {
                drawOval(eye, Offset(-15f, -20f), Size(30f, 40f))
                drawCircle(Color.White, 5.6f, Offset(-4f - pose.gaze * 2, -8f))
                drawCircle(ice, 2.6f, Offset(6f, 8f))
            }
        }
    }
}

private class PerchedBird {
    private val head = BirdFace()
    private val shadow = light(121f, 229f, 83f, 0x61052f66, 0x00052f66)
    private val feet = shape("M105 199 L99 226 M141 199 L147 226 M86 228 Q99 220 110 228 M136 228 Q147 220 160 228")
    private val legs = line(9f)
    private val toes = line(5f)
    private val tail = shape("M80 151 Q63 188 17 196 Q32 207 56 202 L45 215 Q71 216 94 187Z")
    private val belly = light(139f, 166f, 58f, 0xffffffff, 0xffecf9ff, 0xff9dceff, 0xff3076ce)
    private val wing = shape("M119 165 Q115 135 81 144 C47 152 64 171 33 185 Q77 215 115 179 Q121 173 119 165Z")
    private val feathers = light(72f, 144f, 51f, 0xff76deff, 0xff0a91ff, 0xff0561d7, 0xff063488)
    private val check = shape("M67 168 L78 178 L99 155")
    private val tick = line(8f)
    private val edge = line(3.5f)

    fun DrawScope.draw(p: BirdPose, dark: Boolean) {
        val outline = if (dark) ice else Color(0xff0646a3)
        scale(1f, .16f, Offset(121f, 229f)) { drawCircle(shadow, 83f, Offset(121f, 229f)) }
        drawPath(feet, if (dark) ice else ink, style = legs)
        drawPath(feet, Color(0xffffb32d), style = toes)
        rotate(14f * p.tail, Offset(78f, 168f)) {
            drawPath(tail, Color(0xff0b6be5))
            drawPath(tail, outline, style = edge)
        }
        scale(1f + .025f * p.breath, 1f + .045f * p.breath, Offset(120f, 215f)) {
            drawOval(belly, Offset(60f, 111f), Size(120f, 104f))
            drawOval(outline, Offset(60f, 111f), Size(120f, 104f), style = edge)
            drawOval(ink.copy(.15f), Offset(78f, 119f), Size(100f, 48f))
            translate(48f + 6 * p.turn, 8f + p.down * 5) {
                rotate(p.tilt, Offset(82f, 130f)) {
                    scale(.83f, .81f, Offset.Zero) { with(head) { draw(p, front = false, rim = dark) } }
                }
            }
            rotate(61f * p.wing - 3 * p.breath, Offset(102f, 160f)) {
                translate(1f, 5f) { drawPath(wing, ink.copy(.20f)) }
                drawPath(wing, feathers)
                drawPath(wing, outline, style = edge)
                drawPath(check, Color.White, style = tick)
            }
        }
    }
}
