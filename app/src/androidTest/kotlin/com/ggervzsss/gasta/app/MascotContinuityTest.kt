package com.ggervzsss.gasta.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.home.HomeHeader
import org.junit.Rule
import org.junit.Test

class MascotContinuityTest {
    @get:Rule val ui = createComposeRule()

    private fun advance(ms: Long) {
        ui.mainClock.advanceTimeBy(ms)
        ui.waitForIdle()
    }

    @Test fun flightFinishesWhileHomeIsDisposedAndTheClockSleepsUntilReturn() {
        var home by mutableStateOf(true)
        lateinit var motion: HomeMotion
        ui.mainClock.autoAdvance = false
        ui.setContent {
            GastaTheme(false, false) {
                motion = checkNotNull(rememberHomeMotion(visible = home))
                if (home) HomeHeader({}, motion)
            }
        }
        advance(96)
        ui.onNodeWithContentDescription("Fly Gasta mascot").performClick()
        advance(720)
        val outbound = motion.bird.travel
        ui.runOnUiThread { home = false }
        advance(960)
        check(motion.bird.travel > outbound + .3f)
        ui.runOnUiThread { home = true }
        advance(128)
        check(motion.bird.lift > 40f)
        ui.onRoot().captureFixture("return-mid-flight")
        ui.runOnUiThread { home = false }
        advance(3200)
        check(!motion.active && motion.bird == BirdPose())
        val phase = motion.phaseMillis
        advance(7500)
        check(!motion.active && motion.phaseMillis == phase)
        ui.runOnUiThread { home = true }
        advance(128)
        check(!motion.active)
        ui.mainClock.advanceTimeUntil(6500) { motion.active }
    }

    @Test fun onlyASheetThatCoversTheHeaderBlocksTheNextAction() {
        var tall by mutableStateOf(false)
        lateinit var motion: HomeMotion
        ui.mainClock.autoAdvance = false
        ui.setContent {
            GastaTheme(false, false) {
                motion = checkNotNull(rememberHomeMotion())
                CompositionLocalProvider(LocalHeaderVisibility provides motion.header) {
                    Box(Modifier.fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)) {
                        HomeHeader({}, motion)
                    }
                    GastaSheet("Test sheet", {}) {
                        if (tall) Spacer(Modifier.fillMaxSize()) else Text("Short sheet")
                    }
                }
            }
        }
        ui.waitUntil(10000) {
            advance(64)
            motion.header.sheets.isNotEmpty()
        }
        advance(700)
        check(motion.header.visible)
        ui.runOnUiThread { tall = true }
        advance(900)
        check(!motion.header.visible)
        advance(8000)
        check(!motion.active)
        ui.runOnUiThread { tall = false }
        advance(900)
        check(motion.header.visible)
        ui.mainClock.advanceTimeUntil(6500) { motion.active }
    }
}
