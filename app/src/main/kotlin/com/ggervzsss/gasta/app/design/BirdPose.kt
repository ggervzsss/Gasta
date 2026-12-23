package com.ggervzsss.gasta.app.design

import kotlin.math.PI
import kotlin.math.sin

internal data class BirdPose(
    val gaze: Float = 0f, val down: Float = 0f, val turn: Float = 0f, val tilt: Float = 0f,
    val blink: Float = 0f, val breath: Float = 0f, val wing: Float = 0f, val tail: Float = 0f,
    val chirp: Float = 0f, val tuck: Float = 0f,
    // Travel is a fraction of the available lane. Lift and foot positions use the 250-unit drawing.
    val travel: Float = 0f, val lift: Float = 0f, val crouch: Float = 0f,
    val neck: Float = 0f, val reverse: Float = 0f, val brake: Float = 0f, val reach: Float = 0f,
    val stride: Float = 0f, val step: Float = 0f, val spread: Float = 0f,
)

/** Milliseconds. The eyes find a target before the head follows. */
internal enum class BirdAction(val millis: Int, val travel: Boolean = false) {
    Flow(2500), Blink(230), Listen(1490), LookDown(1340), Greet(1270),
    Survey(2220), Stretch(2020), Preen(2310), Shake(990), Chirrup(1040), Doze(2700),
    Hop(1280), Walk(10430, true), Fly(3900, true);

    fun pose(elapsed: Float): BirdPose {
        // Stretch the flight path without slowing the wing beats.
        val ms = if (this == Fly) elapsed / 1.5f else elapsed
        fun ease(start: Int, end: Int): Float {
            val u = ((ms - start) / (end - start)).coerceIn(0f, 1f)
            return u * u * (3 - 2 * u)
        }
        fun glance(start: Int, hold: Int, end: Int) = ease(start, start + 100) - ease(hold, end)
        fun pulse(start: Int, end: Int): Float {
            if (ms <= start || ms >= end) return 0f
            val s = sin(PI * (ms - start) / (end - start)).toFloat()
            return s * s
        }
        fun blink(start: Int) = ease(start, start + 72) - ease(start + 102, start + 230)
        // Ballistic arc with a separate crouch for takeoff and landing.
        fun arc(start: Int, end: Int): Float {
            val u = ((ms - start) / (end - start)).coerceIn(0f, 1f)
            return 4 * u * (1 - u)
        }
        val breath = pulse(0, millis)
        return when (this) {
            Flow -> BirdPose(
                gaze = -glance(170, 1400, 1680), turn = -(ease(300, 820) - ease(1390, 2010)),
                tilt = -9f * pulse(405, 1890), blink = blink(1670), breath = breath,
                tail = pulse(650, 1530) - .35f * pulse(1530, 2110),
            )
            Blink -> BirdPose(blink = blink(0))
            Listen -> BirdPose(
                gaze = glance(0, 920, 1080), turn = .55f * pulse(60, 1390),
                tilt = 12f * pulse(180, 1350), breath = breath, tail = pulse(400, 1490),
            )
            LookDown -> BirdPose(
                gaze = .5f * glance(0, 890, 1050), down = ease(0, 215) - ease(885, 1270),
                tilt = 6f * pulse(95, 1320), blink = blink(1010), tail = .55f * breath,
            )
            Greet -> BirdPose(
                turn = -.52f * breath, tilt = 10f * pulse(145, 930) - 4f * pulse(930, 1270),
                blink = blink(35), breath = 1.45f * breath,
                wing = (ease(75, 365) - ease(800, 1180)) * (1f - .27f * pulse(370, 790)),
                chirp = pulse(260, 480) + .7f * pulse(540, 745),
                tail = pulse(180, 765) - .55f * pulse(765, 1270),
            )
            Survey -> {
                val scan = glance(0, 650, 780) - glance(680, 1640, 1870)
                BirdPose(gaze = scan, turn = .4f * pulse(65, 790) - .95f * pulse(775, 2130),
                    tilt = 8 * pulse(120, 760) - 10 * pulse(870, 2010), blink = blink(675),
                    breath = breath, tail = pulse(800, 1490))
            }
            Stretch -> {
                val reach = ease(110, 760) - ease(1250, 1880)
                BirdPose(wing = reach, spread = .7f * reach, tilt = -12 * reach,
                    breath = 1.5f * reach, blink = ease(330, 510) - ease(1160, 1410),
                    tail = -reach, chirp = pulse(590, 1240), crouch = .5f * pulse(1660, 2020))
            }
            Preen -> {
                val curl = ease(110, 580) - ease(1700, 2230)
                // Draw the bill along each feather, releasing before resetting.
                fun stroke(start: Int) = ease(start, start + 225) - ease(start + 240, start + 350)
                val nibble = stroke(515) + stroke(900) + stroke(1310)
                BirdPose(gaze = -glance(0, 1810, 2120), turn = -curl, down = curl,
                    tilt = 17 * curl + 8 * nibble, tuck = .62f * curl + .38f * nibble,
                    wing = .23f * curl - .14f * nibble, blink = blink(590) + blink(1390),
                    chirp = nibble, tail = .6f * nibble, breath = breath)
            }
            Shake -> {
                val ruffle = sin(6 * PI * ms / millis).toFloat() * breath
                BirdPose(turn = .4f * ruffle, tilt = 13 * ruffle, tail = -ruffle,
                    blink = ease(110, 240) - ease(605, 780), breath = 1.4f * breath,
                    wing = .25f * (breath - ruffle))
            }
            Chirrup -> BirdPose(chirp = pulse(125, 340) + pulse(380, 560) + pulse(610, 920),
                tilt = -7 * breath, tail = pulse(80, 450) - .5f * pulse(450, 940), breath = breath)
            Doze -> BirdPose(blink = ease(70, 530) - ease(1940, 2100),
                tilt = 12 * pulse(210, 2360), down = pulse(380, 2300),
                crouch = pulse(0, 2550), breath = pulse(680, 1750), tail = pulse(2000, 2700))
            Hop -> {
                val jump = arc(185, 510) + .57f * arc(680, 920)
                BirdPose(lift = 46 * jump, wing = .21f * jump, tail = -jump, tilt = -8 * jump,
                    crouch = pulse(0, 185) + pulse(510, 680) + .6f * pulse(920, 1170),
                    blink = blink(1040), chirp = pulse(790, 1020))
            }
            Walk -> {
                // Cross the available gap with short, alternating steps. Hold both
                // feet at the far end for the pivot before heading back slightly faster.
                val returning = ms >= 5660
                val direction = if (returning) -1f else 1f
                val steps = (if (returning) (ms - 5660) / 155 else (ms - 160) / 180).coerceIn(0f, 28f)
                val beat = steps.toInt().coerceAtMost(27)
                val u = steps - beat
                val side = if (beat % 2 == 0) 1f else -1f
                // Half strides at both ends let the feet start and finish together.
                val stride = when (beat) {
                    0 -> u
                    27 -> 1 - u
                    else -> side * (2 * u - 1)
                }
                val distance = steps - .5f * (steps.coerceAtMost(1f) + (steps - 27).coerceAtLeast(0f))
                val thrust = (u / .45f).coerceIn(0f, 1f)
                val lead = (thrust * thrust * (3 - 2 * thrust) - u) * if (beat == 0 || beat == 27) .5f else 1f
                val bounce = 4 * u * (1 - u)
                val pivot = ease(5300, 5620) - ease(10070, 10410)
                BirdPose(
                    travel = if (returning) (27 - distance) / 27 else distance / 27,
                    neck = direction * lead, stride = direction * stride, step = side * bounce,
                    tilt = direction * 1.5f * side * bounce, breath = .35f * bounce, tail = bounce,
                    gaze = glance(0, 5130, 5230) - glance(5230, 9960, 10080),
                    turn = .42f * pulse(0, 5220) - .48f * (ease(5250, 5470) - ease(9950, 10230)),
                    reverse = pivot, blink = blink(2680) + blink(5290) + blink(8180) + blink(10080),
                    crouch = .45f * (pulse(5200, 5660) + pulse(10000, 10430)))
            }
            Fly -> {
                // Leg extension launches the body at the start of the first downstroke.
                // Shorten the recovery stroke, then flare and reach for the perch before contact.
                val air = ease(220, 505) - ease(2000, 2300)
                val open = ease(75, 220) - ease(2300, 2520)
                val brake = ease(1850, 2140) - ease(2300, 2510)
                val beat = 2 * PI * (elapsed - 330).coerceAtLeast(0f) / 205
                val raised = .5f + .5f * kotlin.math.cos(beat).toFloat()
                val recovery = maxOf(0f, -sin(beat).toFloat())
                val flap = open * (.09f + .91f * raised)
                val steer = ease(920, 1170) - ease(2250, 2520)
                val bank = pulse(940, 1420)
                BirdPose(travel = ease(220, 1220) - ease(1280, 2300),
                    lift = air * (56 - 6 * raised), spread = open, brake = brake,
                    reach = open * (1 - .48f * recovery), wing = flap + (.8f - flap) * brake,
                    tilt = 7 * air - 14 * steer - 9 * bank, tail = -.6f * air + .35f * flap, blink = blink(2300),
                    gaze = glance(0, 845, 990) - glance(990, 2160, 2410),
                    turn = .46f * pulse(0, 1030) - .55f * steer, reverse = ease(975, 1260) - ease(2340, 2580),
                    crouch = pulse(0, 220) + pulse(2300, 2600))
            }
        }
    }
}
