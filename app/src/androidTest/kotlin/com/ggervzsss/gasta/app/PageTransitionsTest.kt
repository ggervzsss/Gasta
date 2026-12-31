package com.ggervzsss.gasta.app

import androidx.activity.BackEventCompat
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.datastore.preferences.core.edit
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.settings.Appearance
import com.ggervzsss.gasta.app.settings.DisplayPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

/** Exercise real route origins without requiring an empty ledger or writing a transaction. */
class PageTransitionsTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = returningUserFixture()
    }
    private val reduced = InstrumentationRegistry.getArguments().getString("reduced") == "true"
    @get:Rule val ui = createAndroidComposeRule<MainActivity>(ComposeUiTestConfig(
        effectContext = object : MotionDurationScale {
            override val scaleFactor = if (reduced) 0f else 1f
        },
    ))
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private fun node(match: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(20000) { ui.onAllNodes(match).fetchSemanticsNodes().size == 1 }
        return ui.onNode(match)
    }
    private fun icon(name: String) = node(hasContentDescription(name)).performClick()
    private fun tap(name: String) = node(hasText(name) and hasClickAction()).performClick()
    private fun inTheme(test: () -> Unit) {
        val app = ui.activity.application
        val original = runBlocking { DisplayPreferences.read(app.preferences.data.first()) }
        fun apply(style: Appearance) = runBlocking { app.preferences.edit { DisplayPreferences.write(it, style) } }
        try {
            apply(original.copy(mode = if (theme == "dark") "Dark" else "Light"))
            node(hasContentDescription("Settings")).assertIsDisplayed()
            test()
        } finally {
            ui.mainClock.autoAdvance = true
            apply(original)
        }
    }

    private fun frame(label: String, elapsed: Long) {
        ui.mainClock.advanceTimeBy(elapsed)
        ui.waitForIdle()
        captureFixtureWindow("transition-$label-$theme")
    }

    @Test fun dockLiftSettingsPushAndCancelledBack() = inTheme {
        val clock = ui.mainClock
        val dispatcher = ui.activity.onBackPressedDispatcher
        clock.autoAdvance = false
        icon("Accounts")
        frame("lift", 128)
        val midway = ui.onNodeWithText("Accounts").fetchSemanticsNode().boundsInRoot
        frame("accounts", 450)
        val end = ui.onNodeWithText("Accounts").fetchSemanticsNode().boundsInRoot
        assertEquals(end.left, midway.left, 1f)
        assertTrue(midway.top > end.top)
        icon("Back")
        frame("lower", 96)
        clock.advanceTimeBy(400)
        icon("Settings")
        frame("fade", 96)
        clock.advanceTimeBy(400)
        tap("Appearance")
        frame("child", 112)
        val moving = ui.onNodeWithText("Display mode").fetchSemanticsNode().boundsInRoot
        clock.advanceTimeBy(400)
        val resting = ui.onNodeWithText("Display mode").fetchSemanticsNode().boundsInRoot
        assertTrue(moving.left > resting.left)
        fun event(p: Float) = BackEventCompat(420f * p, 420f, p, BackEventCompat.EDGE_LEFT)
        ui.runOnUiThread { dispatcher.dispatchOnBackStarted(event(0f)) }
        clock.advanceTimeBy(32)
        ui.runOnUiThread { dispatcher.dispatchOnBackProgressed(event(.56f)) }
        frame("predict", 112)
        ui.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
        frame("cancel", 840)
        node(hasText("Display mode")).assertIsDisplayed()
        ui.runOnUiThread { dispatcher.onBackPressed() }
        frame("reverse", 112)
        clock.advanceTimeBy(500)
        node(hasText("Organize")).assertIsDisplayed()
        icon("Back")
        clock.advanceTimeBy(500)
        node(hasContentDescription("Settings")).assertIsDisplayed()
    }

    @Test fun menuReturnsHomeAndSearchReturnsToHistory() = inTheme {
        for (name in listOf("History", "Analytics", "Payments", "Loans", "Groups", "Money Notes")) {
            icon("App Menu")
            tap(name)
            node(hasContentDescription("Back")).assertIsDisplayed()
            if (name == "History") {
                icon("Search all dates")
                node(hasText("Search history") and !hasSetTextAction()).assertIsDisplayed()
                ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
                node(hasContentDescription("Search all dates")).assertIsDisplayed()
            }
            icon("Back")
            node(hasContentDescription("App Menu")).assertIsDisplayed()
            ui.onNodeWithContentDescription("Close App Menu").assertDoesNotExist()
        }
    }

    @Test fun leavingEntryThroughTheDockDiscardsOnlyAfterApproval() = inTheme {
        icon("Manual Expense")
        icon("Accounts")
        node(hasText("Accounts")).assertIsDisplayed()
        icon("Back")
        ui.onNodeWithText("Add expense").assertDoesNotExist()
        icon("Manual Expense")
        tap("7")
        icon("App Menu")
        tap("Analytics")
        tap("Keep editing")
        node(hasText("Manual Entry")).assertIsSelected()
        icon("Accounts")
        node(hasText("Discard")).assertIsDisplayed()
        ui.mainClock.autoAdvance = false
        tap("Discard")
        frame("entry-handoff", 64)
        ui.mainClock.autoAdvance = true
        node(hasText("Accounts")).assertIsDisplayed()
        icon("Back")
        node(hasContentDescription("Settings")).assertIsDisplayed()
        ui.onNodeWithText("Add expense").assertDoesNotExist()
    }
}
