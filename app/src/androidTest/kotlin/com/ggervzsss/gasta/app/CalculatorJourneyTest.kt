package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.settings.Appearance
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

class CalculatorJourneyTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = returningUserFixture()
    }
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private fun await(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(15_000) { ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        return ui.onAllNodes(matcher).onLast()
    }
    private fun icon(label: String) = await(hasContentDescription(label)).performClick()
    private fun tap(label: String) = await(hasText(label) and hasClickAction()).performClick()

    @Test fun navigateWithinAmountCalculateWithoutPostingAndCloseFromDock() {
        val store = (ui.activity.application as GastaApplication).ledger.get()
        val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
        await(hasText("Set budget"))
        icon("Settings")
        tap("Appearance")
        tap("Display mode")
        tap(if (theme == "dark") "Dark" else "Light")
        icon("Back")
        icon("Back")
        icon("Back")
        val before = runBlocking {
            val home = store.home()
            assertEquals(0L, home.cursor.revision)
            store.save(home.command(add = listOf(Entry(Start(50000), System.currentTimeMillis(), "Asia/Manila"))))
            store.home()
        }
        await(hasText("₱500.00"))
        icon("Manual Expense")
        await(hasText("Manual Entry")).assertIsSelected()
        ui.onNodeWithContentDescription("Back").assertDoesNotExist()
        fun keypadTop() = await(hasText("1")).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        val top = keypadTop()
        tap("8")
        tap("5")
        icon("Plus")
        tap("3")
        tap("0")
        val save = await(hasText("Save expense · ₱115.00")).assertIsEnabled().assertIsDisplayed()
        val dock = await(hasContentDescription("Close expense entry")).fetchSemanticsNode().boundsInRoot
        val operators = await(hasContentDescription("Plus")).fetchSemanticsNode().boundsInRoot
        val lastKey = await(hasText("0")).fetchSemanticsNode().boundsInRoot
        assertTrue(save.fetchSemanticsNode().boundsInRoot.bottom <= operators.top)
        assertTrue("Keypad must clear the dock", lastKey.bottom <= dock.top)
        assertEquals(top, keypadTop(), 1f)
        captureFixtureWindow("manual-$theme")
        icon("Show cursor navigation")
        icon("Move cursor left")
        assertEquals(top, keypadTop(), 1f)
        captureFixtureWindow("cursor-$theme")
        icon("Backspace")
        tap("2")
        icon("End of amount")
        icon("Show operators")
        icon("Calculate")
        await(hasText("₱105")).assertIsDisplayed()
        assertEquals(before.cursor, runBlocking { store.home().cursor })
        icon("Clear amount")
        await(hasText("Save expense")).assertIsNotEnabled()
        tap("Quick Add")
        await(hasText("Pinned presets")).assertIsDisplayed()
        icon("Change date and time")
        await(hasText("Expense time"))
        captureFixtureWindow("quick-time-$theme")
        icon("Close")
        await(hasSetTextAction()).performClick()
        tap("Manual Entry")
        await(hasContentDescription("Calculate")).assertIsDisplayed()
        icon("Change date and time")
        await(hasText("Expense time"))
        icon("Close")
        icon("App Menu")
        listOf("History", "Analytics", "Payments", "Loans", "Groups", "Money Notes").forEach {
            await(hasText(it)).assertIsDisplayed()
        }
        captureFixtureWindow("entry-menu-$theme")
        icon("Close App Menu")
        tap("Quick Add")
        icon("Close expense entry")
        await(hasContentDescription("Manual Expense"))
        assertEquals(before.cursor, runBlocking { store.home().cursor })
    }
}
