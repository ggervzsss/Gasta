package com.ggervzsss.gasta.app.design

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class BirdWalkTest {
    @Test fun dealsTheProposedMixWithoutRepeatsEvenAtRefill() {
        for (seed in 1..100) {
            val routine = BirdRoutine(Random(seed))
            val walks = List(100) { routine.nextWalk() }
            assertTrue(walks.zipWithNext().none { (a, b) -> a.kind == b.kind })
            assertEquals((10..14).toSet(), walks.map { it.stop }.toSet())
            for (bag in walks.chunked(20)) {
                assertEquals(listOf(8, 5, 4, 1, 1, 1), WalkKind.entries.map { kind -> bag.count { it.kind == kind } })
            }
        }
    }

    @Test fun allRoutesPlantEachFootAndPivotBeforeChangingDirection() {
        for (kind in WalkKind.entries) for (stop in listOf(10, 14)) {
            val walk = BirdWalk(kind, stop)
            var prior = walk.pose(0f)
            for (ms in 1..walk.millis) {
                val p = walk.pose(ms.toFloat())
                assertTrue(p.travel in 0f..1f && p.blink in 0f..1f && p.gaze in -1f..1f)
                assertTrue(p.step in -1f..1f && p.stride in -1f..1f)
                if (p.step != 0f) {
                    val forward = ms < walk.pivot
                    assertEquals(if (forward) 0f else 1f, p.reverse, 0f)
                    assertTrue(if (forward) p.travel >= prior.travel else p.travel <= prior.travel)
                    val side = if (p.step > 0) 1 else -1
                    fun planted(b: BirdPose) = b.travel * 162 - side * b.stride * 3
                    if (prior.step * side > 0) assertEquals(planted(prior), planted(p), .001f)
                }
                prior = p
            }
            assertEquals(1f, walk.pose(walk.pivot.toFloat()).travel, 0f)
            assertEquals(0f, prior.travel, 0f)
            assertEquals(0f, prior.reverse, 0f)
            assertNull(prior.effects)
        }
    }

    @Test fun headStaysSteadyWhileWalkingInBothDirections() {
        val walk = BirdWalk(WalkKind.Plain)
        for (range in listOf(800..3100, 4600..7150)) {
            fun head(p: BirdPose) = 162 * p.travel + p.neck * 48 / 250
            for (ms in range step 16) {
                val p = walk.pose(ms.toFloat())
                val dx = head(walk.pose(ms + 16f)) - head(p)
                assertTrue(if (ms < walk.pivot) dx in 0f..1.6f else dx in -1.6f..0f)
                assertTrue(abs(p.tilt) < 1 && abs(p.bob - p.nod - 4) < 1.2f)
            }
        }
    }

    @Test fun stopGesturesAreStationaryAndReturnToTheirRoute() {
        for (kind in WalkKind.entries - WalkKind.Plain) {
            val walk = BirdWalk(kind)
            val pause = (0..kind.pause step 20).map { walk.pose((walk.stopAt + it).toFloat()) }
            assertTrue(pause.all { it.travel == 11f / 27 && it.step == 0f })
            when (kind) {
                WalkKind.Survey -> assertTrue(pause.any { it.turn < -.8f })
                WalkKind.Stretch -> assertTrue(pause.any { it.spread > .5f })
                WalkKind.Preen -> assertTrue(pause.any { it.tuck > .9f })
                else -> assertTrue(pause.any { it.effects?.coinTime == 0f && it.down > .9f })
            }
        }
    }

    @Test fun showerOpensAtRestAndFoldsOnlyAfterGettingHome() {
        val walk = BirdWalk(WalkKind.Shower)
        assertEquals(12500, walk.millis)
        fun at(time: Int) = walk.pose((walk.returning + time).toFloat())
        assertTrue(at(930).down < -.8f && at(930).step == 0f)
        assertEquals(0f, at(1300).effects!!.open, 0f)
        for (ms in 1800..5100) {
            val p = at(ms)
            assertEquals(1f, p.effects!!.open, 0f)
            assertEquals(1f, p.effects.raised, 0f)
            assertEquals(1f, p.reverse, 0f)
            assertEquals(walk.returnPosition(ms.toFloat()), p.travel, .0001f)
        }
        assertEquals(0f, at(5200).travel, 0f)
        assertEquals(0f, at(5600).effects!!.open, 0f)
        assertTrue(at(5600).effects!!.raised > .5f)
        assertNull(at(6200).effects)
    }
}
