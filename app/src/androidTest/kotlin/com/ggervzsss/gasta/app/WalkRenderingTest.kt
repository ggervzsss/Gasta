package com.ggervzsss.gasta.app

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.ggervzsss.gasta.app.design.BirdPose
import com.ggervzsss.gasta.app.design.BirdRoutine
import com.ggervzsss.gasta.app.design.GastaSize
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.design.HomeMotion
import com.ggervzsss.gasta.app.home.HomeHeader
import kotlin.random.Random
import org.junit.Rule
import org.junit.Test

class WalkRenderingTest {
    @get:Rule val ui = createComposeRule()

    @Test fun showerFitsTheHeaderAndRespondsToTapsInBothThemes() {
        var motion by mutableStateOf(HomeMotion())
        var dark by mutableStateOf(false)
        var settings = 0
        ui.setContent {
            GastaTheme(dark, false) {
                Surface(Modifier.padding(horizontal = GastaSize.gutter)) {
                    HomeHeader({ settings++ }, motion)
                }
            }
        }
        val bird = ui.onNodeWithContentDescription("Greet Gasta mascot")
        val home = bird.fetchSemanticsNode().boundsInRoot
        val gear = ui.onNodeWithContentDescription("Settings")
        val bounds = gear.fetchSemanticsNode().boundsInRoot
        fun seek(step: Double = 32.0, match: (BirdPose) -> Boolean) = ui.runOnIdle {
            repeat(35000) {
                motion.advance(step)
                if (match(motion.bird)) return@runOnIdle
            }
            error("Walk did not reach the requested pose")
        }
        for (theme in listOf("light", "dark")) {
            ui.runOnIdle {
                dark = theme == "dark"
                motion = HomeMotion(BirdRoutine(Random(12)))
            }
            seek(120.0) { (it.effects?.coinTime ?: 1f) in -420f..0f }
            ui.onRoot().captureFixture("glint-$theme")
            seek(160.0) { (it.effects?.rainTime ?: -1f) in 800f..1100f }
            ui.onRoot().captureFixture("surprise-$theme")
            seek { (it.effects?.rainTime ?: -1f) > 1350f }
            ui.onRoot().captureFixture("raise-$theme")
            seek { it.effects?.open == 1f && it.travel < .55f }
            val target = bird.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            check(target.left > home.left && target.right < bounds.left)
            val frame = ui.onRoot().captureToImage().asAndroidBitmap()
            ui.onRoot().captureFixture("umbrella-$theme")
            bird.performTouchInput { click() }
            ui.runOnIdle { motion.advance(370.0) }
            check(motion.bird.chirp > .95f && motion.bird.wing == .59f)
            check(!frame.sameAs(ui.onRoot().captureToImage().asAndroidBitmap()))
            seek { it.travel == 0f && it.effects?.open == 1f }
            ui.onRoot().captureFixture("home-umbrella-$theme")
            seek { it.effects?.open == 0f && it.effects.raised > .9f }
            ui.onRoot().captureFixture("folded-$theme")
            seek { !motion.walking }
            check(bird.fetchSemanticsNode().boundsInRoot == home)
            check(gear.fetchSemanticsNode().boundsInRoot == bounds && settings == 0)
        }
        gear.performTouchInput { click() }
        ui.runOnIdle { check(settings == 1) }
    }
}
