package com.ggervzsss.gasta.app.design

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class HeaderTripTest {
    @Test fun requestedWalksVaryTheOutwardLegAndAlwaysShelterOnReturn() {
        val routine = BirdRoutine(Random(24))
        val walks = List(100) { routine.requestedWalk() }
        assertEquals((WalkKind.entries - WalkKind.Shower).toSet(), walks.map { it.kind }.toSet())
        assertTrue(walks.zipWithNext().none { (a, b) -> a.kind == b.kind })
        for (walk in walks) {
            val original = BirdWalk(walk.kind, walk.stop)
            for (ms in 0 until walk.returning step 33) {
                assertEquals(original.pose(ms.toFloat()), walk.pose(ms.toFloat()))
            }
            val shelter = walk.pose(walk.returning + 3000f)
            assertEquals(1f, shelter.effects!!.open, 0f)
            assertTrue(shelter.travel in 0.1f..0.9f)
            assertEquals(1f, walk.pose(walk.home.toFloat()).effects!!.open, 0f)
            assertTrue(walk.pose(walk.home + 560f).effects!!.open in 0.01f..0.99f)
            assertEquals(0f, walk.pose(walk.home + 900f).effects!!.open, 0f)
            assertNull(walk.pose(walk.millis.toFloat()).effects)
        }
    }

    @Test fun idleGlanceEasesOutAndTravelDoesNotResetTheLogoClock() {
        val motion = HomeMotion(BirdRoutine(Random(20)))
        motion.advance(1000.0)
        val glance = motion.bird
        motion.requestTrip(BirdAction.Fly)
        motion.advance(75.0)
        assertEquals(glance.tilt / 2, motion.bird.tilt, .001f)
        motion.advance(75.0)
        assertEquals(0f, motion.bird.tilt, 0f)
        motion.advance(1300.0)
        assertTrue(motion.bird.lift > 40f && motion.bird.travel > .4f)
        assertEquals(2450, motion.phaseMillis)
    }

    @Test fun onlyLastRequestRunsAfterLandingAndIdleTripsStaySpaced() {
        val routine = BirdRoutine(Random(11))
        val motion = HomeMotion(routine)
        motion.requestTrip(BirdAction.Walk)
        motion.advance(1000.0)
        val before = motion.bird
        repeat(5) {
            motion.requestTrip(BirdAction.Walk)
            motion.requestTrip(BirdAction.Fly)
        }
        assertEquals(before, motion.bird)
        var umbrella = false
        while (motion.walking) {
            motion.advance(32.0)
            if (motion.bird.effects?.open == 1f) umbrella = true
        }
        assertTrue(umbrella)
        assertEquals(0f, motion.bird.travel, 0f)
        motion.advance(200.0)
        motion.advance(1200.0)
        assertTrue(motion.bird.lift > 40f)
        motion.advance(4000.0)
        motion.advance(600.0)
        assertEquals(BirdPose(), motion.bird)
        repeat(3) { assertFalse(routine.next().travel) }
    }
}
