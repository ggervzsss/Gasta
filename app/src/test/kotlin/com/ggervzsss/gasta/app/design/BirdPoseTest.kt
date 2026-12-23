package com.ggervzsss.gasta.app.design

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class BirdPoseTest {
    @Test fun everyGestureLandsAtRestWithoutOvershooting() {
        for (action in BirdAction.entries) {
            for (t in 0..action.millis) {
                val pose = action.pose(t.toFloat())
                assertTrue(pose.blink in 0f..1f && pose.wing in 0f..1f && pose.chirp in 0f..1f)
                assertTrue(pose.turn in -1f..1f && pose.down in 0f..1f && pose.gaze in -1f..1f)
                assertTrue(pose.travel in 0f..1f && pose.lift in 0f..60f && pose.spread in 0f..1f)
                assertTrue(pose.step in -1f..1f && pose.stride in -1f..1f && pose.tuck in 0f..1f)
                if (t == 0 || t == action.millis) {
                    // Signed zero is also at rest.
                    with(pose) {
                        assertTrue(listOf(gaze, down, turn, tilt, blink, breath, wing, tail, chirp,
                            tuck, travel, lift, crouch, stride, step, spread, neck, reverse, brake, reach).all { it == 0f })
                    }
                }
            }
        }
    }

    @Test fun eyesLeadTheHeadAndGreetingRaisesWing() {
        val glance = BirdAction.Flow.pose(295f)
        assertTrue(glance.gaze < -.9f && glance.turn == 0f)
        assertTrue(BirdAction.Flow.pose(1000f).turn < -.9f)
        assertTrue(BirdAction.Greet.pose(365f).wing > .95f)
    }

    @Test fun walkPlantsEachFootAndFlightTakesOffThenLands() {
        for (step in 0..27) {
            val side = if (step % 2 == 0) 1 else -1
            fun stanceX(p: BirdPose) = p.travel * 162 - side * p.stride * 3
            val start = 160f + step * 180
            val planted = stanceX(BirdAction.Walk.pose(start))
            for (t in 1..179) {
                val p = BirdAction.Walk.pose(start + t)
                assertTrue(p.step * side > 0)
                assertEquals(planted, stanceX(p), .001f)
            }
        }
        val apex = BirdAction.Fly.pose(1875f)
        assertEquals(1f, apex.travel, .001f)
        assertTrue(apex.lift >= 50 && apex.spread == 1f)
        val departure = BirdAction.Fly.pose(330f)
        assertTrue(departure.wing == 1f && departure.lift == 0f && departure.crouch == 0f)
        val approach = BirdAction.Fly.pose(3225f)
        assertTrue(approach.brake == 1f && approach.reverse == 1f && approach.lift > 0f)
        assertTrue(BirdAction.Fly.pose(3675f).crouch > .5f)
    }

    @Test fun returnTripFacesHomeAndWalksWithPlantedFeet() {
        for (step in 0..27) {
            val side = if (step % 2 == 0) 1 else -1
            val start = 5660f + step * 155
            fun stanceX(p: BirdPose) = p.travel * 162 - side * p.stride * 3
            val planted = stanceX(BirdAction.Walk.pose(start))
            for (t in 1..154) {
                val p = BirdAction.Walk.pose(start + t)
                assertEquals(0f, p.lift, 0f)
                assertTrue(p.step * side > 0 && p.reverse == 1f && p.turn <= 0f)
                assertEquals(planted, stanceX(p), .001f)
            }
        }
        for (t in 1920..3450) {
            val p = BirdAction.Fly.pose(t.toFloat())
            assertTrue(p.reverse == 1f && p.turn < 0f)
        }
    }

    @Test fun idleSelectionVariesWithoutRepeatingRecentGesturesOrTrips() {
        repeat(80) { seed ->
            val routine = BirdRoutine(Random(seed))
            val actions = listOf(BirdAction.Flow) + List(200) { routine.next() }
            assertEquals((BirdAction.entries - BirdAction.Greet).toSet(), actions.take(20).toSet())
            for (group in actions.windowed(4)) {
                assertEquals(4, group.distinct().size)
                assertTrue(group.count { it.travel } <= 1)
            }
            assertTrue(List(20) { routine.tempo() }.distinct().size > 10)
            assertTrue(List(20) { routine.pauseAfter(BirdAction.Listen) }.distinct().size > 10)
        }
    }

    @Test fun logoKeepsTimeThroughIdleAndMidFlightGreeting() {
        val motion = HomeMotion(BirdRoutine(Random(12)))
        var greeted = false
        repeat(4000) { tick ->
            motion.advance(32.0)
            assertEquals((tick + 1) * 32 % 2500, motion.phaseMillis)
            if (!greeted && motion.bird.travel > .95f) {
                motion.react(BirdAction.Greet)
                greeted = true
            } else if (greeted && motion.bird.chirp > .95f && motion.bird.travel > .6f) return
        }
        fail("No continuous flight with a greeting")
    }

    @Test fun dockHasOneBoundedPulseBeforeTheEcho() {
        assertEquals(0f, crest(-1f, .04f, .32f), .001f)
        assertEquals(1f, crest(.2f, .04f, .32f), .001f)
        assertEquals(0f, crest(.4f, .04f, .32f), .001f)
    }
}
