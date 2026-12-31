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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun HeaderBird(modifier: Modifier, motion: HomeMotion?, lane: Dp) {
    val bird = remember { PerchedBird() }
    val props = remember { lazy { WalkArtwork() } }
    val dark = LocalGastaColors.current.dark
    val greet = if (motion == null) Modifier else Modifier
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
            role = Role.Button, onClick = { motion.react(BirdAction.Greet) })
        .semantics { contentDescription = "Greet Gasta mascot" }
    // Translate the actual target, leaving the launch anchor at the perch.
    Canvas(modifier.size(48.dp).graphicsLayer {
        translationX = lane.toPx() * (motion?.bird?.travel ?: 0f)
    }.then(greet)) {
        val pose = motion?.bird ?: still
        val width = lane.value * 250f / 48
        val left = -width * pose.travel
        val room = pose.effects?.shelter ?: 0f
        val zoom = 1f - .22f * room
        // The 69 dp header leaves 10.5 dp above and below the 48 dp target.
        scale(size.width / 250, size.height / 250, Offset.Zero) {
            clipRect(left, -54f, left + width + 250, 304f) {
                translate(0f, 35 * room) {
                    scale(zoom, zoom, Offset(120f, 227f)) {
                        val distance = width / zoom
                        pose.effects?.let { with(props.value) { draw(pose, it, distance, dark) } }
                        with(bird) { draw(pose, dark, distance / 54f) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DockBird(label: String, motion: HomeMotion? = null) {
    val face = remember { BirdFace() }
    val dark = LocalGastaColors.current.dark
    val palette = LocalPalette.current
    val backdrop = remember(palette) {
        if (palette.classicGlass) return@remember Brush.radialGradient(
            listOf(palette.dockLight, palette.dockAccent, palette.button),
            Offset(75f, 18f), 193f,
        )
        val colors = if (dark) listOf(Color(0xFF267BDC), Color(0xFF11499B))
            else listOf(Color(0xFF2988F5), Color(0xFF0B5AC4))
        Brush.linearGradient(colors, Offset(50f, 0f), Offset(150f, 200f))
    }
    Canvas(Modifier.size(54.dp).semantics { contentDescription = label }) {
        val light = motion?.buttonLight ?: 0f
        scale(size.width / 200, size.height / 200, Offset.Zero) {
            drawCircle(backdrop, 100f, Offset(100f, 100f))
            if (light > 0) drawCircle(palette.dockLight, 100f, Offset(100f, 100f), alpha = .72f * light)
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
internal fun shape(data: String) = PathParser().parsePathString(data).toPath()
internal fun light(x: Float, y: Float, radius: Float, vararg colors: Long) =
    Brush.radialGradient(colors.map { Color(it) }, Offset(x, y), radius)
internal fun line(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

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
        val yaw = if (front) 0f else .58f * (1 - 2 * pose.reverse) + 1.24f * pose.turn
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

internal class PerchedBird {
    private val head = BirdFace()
    private val shadow = light(121f, 229f, 83f, 0x61052f66, 0x00052f66)
    private val foot = shape("M-12 1 Q0 -7 12 1")
    private val legs = line(9f)
    private val toes = line(5f)
    private val footStrokes = listOf(legs, toes)
    private val tail = shape("M80 151 Q63 188 17 196 Q32 207 56 202 L45 215 Q71 216 94 187Z")
    private val belly = light(139f, 166f, 58f, 0xffffffff, 0xffecf9ff, 0xff9dceff, 0xff3076ce)
    private val wing = shape("M119 165 Q115 135 81 144 C47 152 64 171 33 185 Q77 215 115 179 Q121 173 119 165Z")
    private val feathers = light(72f, 144f, 51f, 0xff76deff, 0xff0a91ff, 0xff0561d7, 0xff063488)
    private val check = shape("M67 168 L78 178 L99 155")
    private val tick = line(8f)
    private val edge = line(3.5f)

    fun DrawScope.draw(p: BirdPose, dark: Boolean, halfStride: Float) {
        val outline = if (dark) ice else Color(0xff0646a3)
        val height = p.lift / 60
        scale(1f - .3f * height, .16f, Offset(121f, 229f)) {
            drawCircle(shadow, 83f, Offset(121f, 229f), alpha = 1f - .65f * height)
        }
        translate(0f, -p.lift) {
            scale(1f - .12f * height, 1f - .12f * height, Offset(121f, 110f)) {
                for (side in -1..1 step 2) {
                    // Counter half a stride so the supporting foot stays planted.
                    val fold = height * (1 - p.brake)
                    val x = 123f + side * (24f + p.stride * halfStride - 8 * fold) - 10 * p.brake
                    val y = 227f - 16 * maxOf(0f, p.step * side) - 20 * fold
                    val ankle = Offset(x, y)
                    val hip = Offset(123f + 18 * side, 196f)
                    for (stroke in footStrokes) {
                        val color = if (stroke == legs) (if (dark) ice else ink) else Color(0xffffb32d)
                        drawLine(color, hip, ankle, stroke.width, cap = StrokeCap.Round)
                        translate(x, y) { drawPath(foot, color, style = stroke) }
                    }
                }
                scale(1f + .04f * p.crouch, 1f - .09f * p.crouch, Offset(120f, 216f)) {
                    translate(0f, -p.bob) { drawBody(p, outline, dark) }
                }
            }
        }
    }

    private fun DrawScope.drawBody(p: BirdPose, outline: Color, dark: Boolean) {
        // Move the shoulder across the chest as the bird turns through a frontal
        // pose. Keep the head and wing volumetric and the white check legible.
        val facing = 1f - 2f * p.reverse
        val side = kotlin.math.abs(facing)
        if (p.spread > 0f) {
            scale(-facing * (.3f + .7f * p.spread), .92f, Offset(125f, 160f)) {
                unfold(p) {
                    drawPath(wing, Color(0xff105fce), alpha = p.spread)
                    drawPath(wing, outline, alpha = p.spread, style = edge)
                }
            }
        }
        scale(facing, 1f, Offset(120f, 168f)) {
            if (p.brake > 0f) {
                rotate(-24f * p.brake, Offset(78f, 168f)) {
                    drawPath(tail, Color(0xff084abb), alpha = p.brake)
                    drawPath(tail, outline, style = edge, alpha = p.brake)
                }
            }
            rotate(14f * p.tail + 12 * p.brake, Offset(78f, 168f)) {
                drawPath(tail, Color(0xff0b6be5))
                drawPath(tail, outline, style = edge)
            }
        }
        scale(1f + .025f * p.breath, 1f + .045f * p.breath, Offset(120f, 215f)) {
            drawOval(belly, Offset(60f, 111f), Size(120f, 104f))
            drawOval(outline, Offset(60f, 111f), Size(120f, 104f), style = edge)
            drawOval(ink.copy(.15f), Offset(78f, 119f), Size(100f, 48f))
            translate(48f - 20 * p.reverse + 6 * p.turn - 28 * p.tuck + p.neck,
                8f + p.down * 5 + 24 * p.tuck + p.nod) {
                rotate(p.tilt, Offset(82f, 130f)) {
                    scale(.83f, .81f, Offset.Zero) { with(head) { draw(p, front = false, rim = dark) } }
                }
            }
            // Exchange the visible wings at the front, without mirroring the badge.
            for (sign in -1..1 step 2) {
                val amount = .5f + .5f * sign * facing
                if (amount <= 0f) continue
                scale(sign * (.56f + .44f * amount), 1f, Offset(120f, 160f)) {
                    unfold(p) {
                        translate(1f, 5f) { drawPath(wing, ink.copy(.20f), alpha = amount) }
                        drawPath(wing, feathers, alpha = amount)
                        drawPath(wing, outline, style = edge, alpha = amount)
                        scale(sign.toFloat(), 1f, Offset(83f, 165f)) {
                            drawPath(check, Color.White, style = tick, alpha = amount * side)
                        }
                    }
                }
            }
        }
    }

    private inline fun DrawScope.unfold(p: BirdPose, draw: DrawScope.() -> Unit) {
        val shoulder = Offset(102f, 160f)
        translate(-18 * p.reach, 0f) {
            rotate((61f - 2f * p.spread) * p.wing - 3 * p.breath, shoulder) {
                scale(1f + .24f * p.reach, 1f - .2f * p.reach, shoulder) { draw() }
            }
        }
    }
}
