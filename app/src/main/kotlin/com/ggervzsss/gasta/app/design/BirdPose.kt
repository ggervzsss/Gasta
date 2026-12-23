package com.ggervzsss.gasta.app.design

import kotlin.math.PI
import kotlin.math.sin

internal data class BirdPose(
    val gaze: Float = 0f, val down: Float = 0f, val turn: Float = 0f, val tilt: Float = 0f,
    val blink: Float = 0f, val breath: Float = 0f, val wing: Float = 0f, val tail: Float = 0f,
    val chirp: Float = 0f,
)

/** Milliseconds. The eyes find a target before the head follows. Feet stay planted. */
internal enum class BirdAction(val millis: Int) {
    Flow(2500), Blink(230), Listen(1490), LookDown(1340), Greet(1270);

    fun pose(ms: Float): BirdPose {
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
        }
    }
}
