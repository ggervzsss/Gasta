package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation3.runtime.NavKey
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.home.HomeScreen
import com.ggervzsss.gasta.ledger.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class AppMenuTest {
    @get:Rule val ui = createComposeRule(ComposeUiTestConfig(testTimeout = 3.minutes))

    @Test fun slideToAnalyticsOrReleaseOutsideWithoutOpeningAnyDestination() {
        val home = Dashboard(Cursor(newId(), position = Position()), "2027-01-01", emptyList())
        val destinations = mutableListOf<NavKey>()
        ui.setContent {
            var menu by remember { mutableStateOf(false) }
            val dark = androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("theme") == "dark"
            GastaTheme(dark, false) {
                HomeScreen(home, false, onMask = {}, onSettings = {}, budgetForm = {}, onAccounts = {},
                    onAdd = {}, onDecrease = {}, onTransfer = {}, onHistory = {},
                    onReceipt = {}, onBudget = {}, onEntry = {}, onMenu = { menu = true },
                    menuOpen = menu, onDismissMenu = { menu = false },
                    onDestination = { destinations.add(it); menu = false })
            }
        }
        fun slide(cancel: Boolean, elapsed: Long) {
            val grid = ui.onNodeWithContentDescription("App Menu")
            val origin = grid.fetchSemanticsNode().boundsInRoot.topLeft
            grid.performTouchInput { down(center); moveBy(Offset(0f, -height.toFloat())) }
            ui.mainClock.advanceTimeBy(elapsed)
            val target = ui.onNodeWithText("Analytics").assertIsDisplayed().fetchSemanticsNode().boundsInRoot.center
            ui.onNodeWithContentDescription("Close App Menu").performTouchInput {
                moveTo(if (cancel) Offset.Zero - origin else target - origin)
                up()
            }
            if (!ui.mainClock.autoAdvance) ui.mainClock.advanceTimeBy(400)
            ui.onNodeWithText("Analytics").assertDoesNotExist()
        }
        slide(cancel = true, elapsed = 500)
        ui.runOnIdle { assertTrue(destinations.isEmpty()) }
        slide(cancel = false, elapsed = 500)
        ui.runOnIdle { assertEquals(listOf<NavKey>(Reports), destinations) }
        ui.mainClock.autoAdvance = false
        try {
            slide(cancel = false, elapsed = 112)
            ui.runOnIdle { assertEquals(listOf<NavKey>(Reports, Reports), destinations) }
        } finally {
            ui.mainClock.autoAdvance = true
        }
    }
}
