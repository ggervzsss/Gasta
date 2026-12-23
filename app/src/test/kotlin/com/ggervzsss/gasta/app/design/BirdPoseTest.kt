package com.ggervzsss.gasta.app.design

import org.junit.Assert.*
import org.junit.Test

class BirdPoseTest {
    @Test fun everyGestureLandsAtRestWithoutOvershooting() {
        for (action in BirdAction.entries) {
            for (t in 0..action.millis) {
                val pose = action.pose(t.toFloat())
                assertTrue(pose.blink in 0f..1f && pose.wing in 0f..1f && pose.chirp in 0f..1f)
                assertTrue(pose.turn in -1f..1f && pose.down in 0f..1f && pose.gaze in -1f..1f)
                if (t == 0 || t == action.millis) {
                    // Signed zero is also at rest.
                    with(pose) {
                        assertTrue(listOf(gaze, down, turn, tilt, blink, breath, wing, tail, chirp).all { it == 0f })
                    }
                }
            }
        }
    }

    @Test fun eyesLeadTheHeadAndOnlyGreetingRaisesWing() {
        val glance = BirdAction.Flow.pose(295f)
        assertTrue(glance.gaze < -.9f && glance.turn == 0f)
        assertTrue(BirdAction.Flow.pose(1000f).turn < -.9f)
        assertTrue(BirdAction.Greet.pose(365f).wing > .95f)
        for (action in BirdAction.entries - BirdAction.Greet) {
            assertTrue((0..action.millis).all { action.pose(it.toFloat()).wing == 0f })
        }
    }

    @Test fun dockHasOneBoundedPulseBeforeTheEcho() {
        assertEquals(0f, crest(-1f, .04f, .32f), .001f)
        assertEquals(1f, crest(.2f, .04f, .32f), .001f)
        assertEquals(0f, crest(.4f, .04f, .32f), .001f)
    }
}
