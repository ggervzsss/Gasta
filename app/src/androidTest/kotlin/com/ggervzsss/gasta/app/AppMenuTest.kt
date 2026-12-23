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
            GastaTheme(false, false) {
                HomeScreen(home, false, onMask = {}, onSettings = {}, budgetForm = {}, onAccounts = {},
                    onRollover = {}, onAdd = {}, onDecrease = {}, onTransfer = {}, onHistory = {},
                    onReceipt = {}, onBudget = {}, onEntry = {}, onMenu = { menu = true },
                    menuOpen = menu, onDismissMenu = { menu = false },
                    onDestination = { destinations.add(it); menu = false })
            }
        }
        fun slide(cancel: Boolean) {
            val grid = ui.onNodeWithContentDescription("App Menu")
            val origin = grid.fetchSemanticsNode().boundsInRoot.topLeft
            grid.performTouchInput { down(center); moveBy(Offset(0f, -height.toFloat())) }
            ui.mainClock.advanceTimeBy(500)
            val target = ui.onNodeWithText("Analytics").assertIsDisplayed().fetchSemanticsNode().boundsInRoot.center
            ui.onNodeWithContentDescription("Close App Menu").performTouchInput {
                moveTo(if (cancel) Offset.Zero - origin else target - origin)
                up()
            }
            ui.onNodeWithText("Analytics").assertDoesNotExist()
        }
        slide(cancel = true)
        ui.runOnIdle { assertTrue(destinations.isEmpty()) }
        slide(cancel = false)
        ui.runOnIdle { assertEquals(listOf<NavKey>(Reports), destinations) }
    }
}
