package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.material3.Text
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.launch.FirstFlight
import com.ggervzsss.gasta.app.launch.Flight
import com.ggervzsss.gasta.app.launch.FlightScene
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

class FirstFlightTest {
    @get:Rule val ui = createComposeRule()

    @Test fun tapSkipsTheFlightAndDoesNotReachHome() {
        ui.mainClock.autoAdvance = false
        ui.setContent {
            GastaTheme(false, false) {
                FirstFlight(cold = true, interrupted = false) { Text("Ledger") }
            }
        }
        ui.mainClock.advanceTimeBy(210)
        ui.onNodeWithContentDescription("Gasta").performClick()
        ui.mainClock.advanceTimeBy(32)
        ui.onNodeWithContentDescription("Gasta").assertDoesNotExist()
        ui.onNodeWithText("Ledger").assertIsDisplayed()
    }

    @Test fun drawDayAndNightThroughReleaseAndArrival() {
        val flight = Flight()
        var dark by mutableStateOf(false)
        ui.setContent { GastaTheme(dark, false) { FlightScene(flight) {} } }
        for (night in listOf(false, true)) {
            ui.runOnIdle { dark = night }
            for (time in listOf(.95f, 1.55f, 1.82f, 2.13f)) {
                runBlocking { flight.clock.snapTo(time) }
                ui.waitForIdle()
                ui.onNodeWithContentDescription("Gasta").assertIsDisplayed()
                ui.onRoot().captureFixture("flight-${if (night) "night" else "day"}-${(time * 100).toInt()}")
            }
        }
    }
}

class ReducedMotionTest {
    @get:Rule val ui = createComposeRule(ComposeUiTestConfig(effectContext = object : MotionDurationScale {
        override val scaleFactor = 0f
    }))

    @Test fun coldStartGoesStraightToHome() {
        ui.setContent {
            GastaTheme(false, false) {
                FirstFlight(cold = true, interrupted = false) { flying -> Text(if (flying) "Flight" else "Ledger") }
            }
        }
        ui.onNodeWithText("Ledger").assertIsDisplayed()
        ui.onNodeWithContentDescription("Gasta").assertDoesNotExist()
    }
}
