package com.ggervzsss.gasta.app

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.home.HomeHeader
import kotlin.random.Random
import org.junit.Rule
import org.junit.Test

class HeaderTapTest {
    @get:Rule val ui = createComposeRule()

    @Test fun emptySpaceStartsTripsAndMovingBirdKeepsItsGreeting() {
        var compact by mutableStateOf(false)
        var settings = 0
        var motion by mutableStateOf(HomeMotion(BirdRoutine(Random(40))))
        ui.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, if (compact) 2f else 1f)) {
                GastaTheme(compact, false) {
                    Surface(Modifier.widthIn(max = if (compact) 320.dp else 640.dp)
                        .padding(horizontal = GastaSize.gutter)) {
                        HomeHeader({ settings++ }, motion)
                    }
                }
            }
        }
        val bird = ui.onNodeWithContentDescription("Greet Gasta mascot")
        val middle = ui.onNodeWithContentDescription("Walk Gasta mascot with umbrella")
        val flight = ui.onNodeWithContentDescription("Fly Gasta mascot")
        val gear = ui.onNodeWithContentDescription("Settings")
        fun advance(ms: Double) = ui.runOnIdle { motion.advance(ms) }
        for (small in listOf(false, true)) {
            ui.runOnIdle {
                compact = small
                motion = HomeMotion(BirdRoutine(Random(40)))
            }
            val start = bird.fetchSemanticsNode().boundsInRoot
            val walk = middle.assertHasClickAction().fetchSemanticsNode().boundsInRoot
            val fly = flight.assertHasClickAction().fetchSemanticsNode().boundsInRoot
            val settingsArea = gear.fetchSemanticsNode().boundsInRoot
            check(start.left >= ui.onNodeWithText("Gasta").fetchSemanticsNode().boundsInRoot.right)
            check(walk.right - start.right >= start.width - 1f)
            check(walk.right <= fly.left && fly.right <= settingsArea.left)
            ui.onNodeWithText("Gasta").performTouchInput { click() }
            gear.performTouchInput { click(Offset(2f, center.y)) }
            advance(1000.0)
            check(settings == 1 && !motion.walking && motion.bird.travel == 0f)
            middle.performTouchInput { click(Offset(width - 6f, center.y)) }
            advance(1200.0)
            check(motion.walking && motion.bird.travel > 0f)
            ui.runOnIdle {
                repeat(500) {
                    motion.advance(32.0)
                    if (motion.bird.effects?.open == 1f) return@runOnIdle
                }
                error("Missing umbrella")
            }
            ui.onRoot().captureFixture("tap-umbrella-$small")
            bird.performTouchInput { click() }
            advance(370.0)
            check(motion.bird.chirp > .95f && motion.bird.effects?.open == 1f)
            advance(8000.0)
            check(!motion.walking && motion.bird.travel == 0f)
            flight.performTouchInput { click(Offset(width - 3f, center.y)) }
            advance(1300.0)
            check(motion.bird.lift > 40f && motion.bird.spread == 1f && settings == 1)
            ui.onRoot().captureFixture("tap-flight-$small")
            gear.performTouchInput { click() }
            ui.runOnIdle { check(settings == 2); settings = 0 }
        }
    }
}
