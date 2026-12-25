package com.ggervzsss.gasta.app.design

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class CoveredMotionTest {
    @Test fun coveringTheBirdDoesNotChangeAnyFrameOfTheCurrentSequence() {
        for (trip in listOf(null, BirdAction.Walk, BirdAction.Fly)) {
            fun sequence() = HomeMotion(BirdRoutine(Random(55))).apply {
                if (trip != null) requestTrip(trip)
                advance(850.0)
                react(BirdAction.Greet)
            }
            val visible = sequence()
            val covered = sequence()
            var umbrella = false
            repeat(500) { tick ->
                if (!visible.active) return@repeat
                visible.advance(32.0)
                covered.advance(32.0, allowNew = tick % 70 >= 60)
                assertEquals(visible.bird, covered.bird)
                if (covered.bird.effects?.open == 1f) umbrella = true
            }
            assertEquals(trip == BirdAction.Walk, umbrella)
            assertFalse(covered.active)
            assertEquals(BirdPose(), covered.bird)
        }
    }

    @Test fun coveredLandingDropsQueuedTripAndDoesNotChooseAnotherAction() {
        val motion = HomeMotion(BirdRoutine(Random(7)))
        motion.requestTrip(BirdAction.Fly)
        motion.advance(1100.0)
        motion.requestTrip(BirdAction.Walk)
        motion.advance(5000.0, allowNew = false)
        repeat(300) {
            motion.advance(100.0, allowNew = false)
            assertFalse(motion.active)
            assertEquals(BirdPose(), motion.bird)
        }
        motion.advance(32.0)
        assertTrue(motion.active)
        assertFalse(motion.walking)
    }

    @Test fun greetingCanFinishAfterTheUnderlyingGesture() {
        val motion = HomeMotion()
        motion.advance(2400.0)
        motion.react(BirdAction.Greet)
        motion.advance(365.0, allowNew = false)
        assertTrue(motion.active && motion.bird.wing > .95f)
        motion.advance(1000.0, allowNew = false)
        assertFalse(motion.active)
        assertEquals(BirdPose(), motion.bird)
    }
}
