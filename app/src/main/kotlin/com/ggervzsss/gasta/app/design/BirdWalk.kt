package com.ggervzsss.gasta.app.design

import kotlin.math.PI
import kotlin.math.sin

internal enum class WalkKind(val weight: Int, val pause: Int, val gesture: BirdAction? = null) {
    Plain(8, 0), Survey(5, 1620, BirdAction.Survey), FindCoin(4, 1050),
    Stretch(1, 1650, BirdAction.Stretch), Preen(1, 1780, BirdAction.Preen), Shower(1, 1050)
}

internal fun Float.ease(from: Int, to: Int): Float {
    val u = ((this - from) / (to - from)).coerceIn(0f, 1f)
    return u * u * (3 - 2 * u)
}

internal fun Float.pulse(from: Int, to: Int): Float {
    if (this <= from || this >= to) return 0f
    val s = sin(PI * (this - from) / (to - from)).toFloat()
    return s * s
}

internal data class WalkEffects(
    val coinTime: Float? = null, val stop: Float = 0f, val rainTime: Float? = null,
    val raised: Float = 0f, val open: Float = 0f, val shelter: Float = 0f,
)

/** Resolve the route once per outing. All times follow the same pausable Home clock. */
internal class BirdWalk(
    val kind: WalkKind, val stop: Int = 11, private val shower: Boolean = kind == WalkKind.Shower,
) {
    private val coin = kind == WalkKind.Shower || kind == WalkKind.FindCoin
    val stopAt = 480 + 140 + stop * 120
    val pivot = 3570 + kind.pause
    val returning = pivot + 550
    val home = returning + if (shower) 4710 else 3300
    val millis = home + if (shower) 2620 else 800
    private val outbound = if (kind == WalkKind.Plain) {
        listOf(Leg(480, pivot, 0, 27))
    } else {
        listOf(Leg(480, stopAt, 0, stop), Leg(stopAt + kind.pause, pivot, stop, 27))
    }
    private val inbound = if (shower) {
        listOf(Leg(0, 710, 27, 21), Leg(1940, 4710, 21, 0))
    } else listOf(Leg(0, 3300, 27, 0))

    fun returnPosition(time: Float) = inbound.firstOrNull { time <= it.end }?.position(time) ?: 0f

    fun pose(ms: Float): BirdPose {
        val back = ms - returning
        val arrival = ms - home
        val local = ms - stopAt
        val far = ms - pivot
        val leg = if (back < 0) outbound.firstOrNull { ms <= it.end } else inbound.firstOrNull { back <= it.end }
        val gait = leg?.sample(if (back < 0) ms else back) ?: BirdPose(travel = if (back < 0) 1f else 0f)
        val finish = arrival - if (shower) 1230 else 0
        val reverse = far.ease(130, 520) - finish.ease(0, 440)
        fun blink(t: Float) = t.ease(0, 48) - t.ease(82, 154)
        val turnHop = far.pulse(210, 460) + finish.pulse(70, 380)
        val observe = far.pulse(-330, 290)
        val inspect = if (coin) local.ease(-200, 170) - local.ease(610, 900) else 0f
        val notice = if (coin) local.ease(-550, -180) - local.ease(-20, 180) else 0f
        val peck = if (coin) local.pulse(400, 680) else 0f
        val gesture = kind.gesture
        if (gesture != null && local in 0f..kind.pause.toFloat()) {
            return gesture.pose(local * gesture.millis / kind.pause).copy(travel = gait.travel)
        }
        val surprise = if (shower) back.pulse(550, 960) else 0f
        val lookUp = if (shower) back.ease(690, 990) - back.ease(1120, 1350) +
            .62f * back.pulse(1760, 2340) + .54f * back.pulse(3010, 3550) + .92f * back.pulse(4590, 5330) else 0f
        val reach = if (shower) back.ease(1100, 1360) - back.ease(1420, 1650) +
            back.ease(5260, 5680) - back.ease(5830, 6030) else 0f
        val rain = if (shower && back in 0f..6030f) back else null
        val effects = when {
            rain != null -> WalkEffects(rainTime = rain,
                raised = back.ease(1040, 1540) - back.ease(5550, 5950),
                open = back.ease(1480, 1770) - back.ease(5150, 5550),
                shelter = back.ease(550, 1350) - back.ease(5550, 6020))
            coin && local in -990f..1240f -> WalkEffects(coinTime = local - 540, stop = stop / 27f)
            else -> null
        }
        val held = effects?.raised ?: 0f
        val pausing = if (kind.gesture != null) local.ease(-150, 0) - local.ease(kind.pause, kind.pause + 150) else 0f
        val outward = ms.ease(180, 330) - far.ease(-10, 110) - pausing
        val inward = far.ease(60, 200) - finish.ease(-350, -180)
        val relaxed = if (shower) finish.pulse(340, 920) else 0f
        val rainBlink = if (shower) blink(back - 640) + blink(back - 1620) + blink(back - 2770) +
            blink(back - 4350) + blink(back - 5510) + blink(finish - 840) else blink(back - 1660)
        return gait.copy(
            reverse = reverse, effects = effects,
            gaze = .76f * (outward - inward) * (1 - reach) + .85f * reach - .45f * relaxed,
            turn = .16f * (outward - inward) + .49f * inspect + .4f * observe + .68f * reach - .35f * relaxed,
            tilt = gait.tilt + 2.6f * notice + 13 * inspect + 19 * peck + 12 * observe +
                8 * surprise + 13 * lookUp - 12 * reach - 8 * relaxed,
            neck = gait.neck + 10 * inspect + 19 * peck,
            down = (.42f * notice + inspect - lookUp + .48f * reach).coerceIn(-1f, 1f),
            nod = gait.nod + 16 * peck - 4 * lookUp,
            blink = blink(ms - 180) + blink(ms - 1190) + (if (coin) blink(local - 490) else 0f) +
                blink(far + 740) + blink(far - 240) + rainBlink + blink(finish - 170),
            crouch = .42f * ms.pulse(250, 650) + .9f * peck + .55f * far.pulse(-10, 610) +
                surprise + .63f * reach + .54f * finish.pulse(0, 420),
            lift = 12 * turnHop + if (shower) 17 * back.pulse(640, 980) else 0f,
            wing = .59f * held + .8f * relaxed,
            tail = gait.tail + inspect + .55f * peck - .7f * surprise,
            chirp = (if (coin) .66f * local.pulse(670, 880) else 0f) + surprise +
                .9f * finish.pulse(430, 620) + .7f * finish.pulse(650, 800),
        )
    }

    // Half strides at each end leave both feet planted during every stop.
    private class Leg(val start: Int, val end: Int, val from: Int, val to: Int) {
        val count = kotlin.math.abs(to - from) + 1
        val direction = if (to > from) 1f else -1f
        private fun steps(time: Float): Float {
            val u = ((time - start) / (end - start)).coerceIn(0f, 1f)
            return count * (u - .044f * sin(2 * PI * u).toFloat())
        }
        private fun distance(s: Float) = s - .5f * (minOf(s, 1f) + maxOf(0f, s - count + 1))
        fun position(time: Float) = (from + direction * distance(steps(time))) / 27f

        fun sample(time: Float): BirdPose {
            val s = steps(time)
            val beat = s.toInt().coerceAtMost(count - 1)
            val u = s - beat
            val side = if (beat % 2 == 0) 1f else -1f
            val stride = when (beat) {
                0 -> u
                count - 1 -> side * (u - 1)
                else -> side * (2 * u - 1)
            }
            val drive = minOf(1f, s, count - s)
            val step = u.pulse(0, 1)
            val sway = sin(PI * s - .38).toFloat() * drive
            // The body rises under a steady gaze. Never snap the head forward on footfall.
            return BirdPose(travel = (from + direction * distance(s)) / 27f,
                stride = direction * stride, step = side * step, bob = 4 * drive + 3.8f * step,
                neck = direction * (2.7f * drive + sway), tilt = direction * .72f * drive + .24f * sway,
                tail = .48f * step, nod = 3.25f * step + .55f * sway)
        }
    }
}
