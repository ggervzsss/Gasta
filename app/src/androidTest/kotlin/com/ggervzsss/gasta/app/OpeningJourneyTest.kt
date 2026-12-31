package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.settings.Appearance
import com.ggervzsss.gasta.ledger.*
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

class OpeningJourneyTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = returningUserFixture()
    }

    @get:Rule val ui = createAndroidComposeRule<MainActivity>(ComposeUiTestConfig(testTimeout = 3.minutes))

    private fun await(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(30_000) { ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        return ui.onAllNodes(matcher).onLast()
    }
    private fun tap(label: String) = await(hasText(label) and hasClickAction()).performClick()

    @Test fun setCashDirectlyOnHomeAndSubmitOnce() {
        val store = (ui.activity.application as GastaApplication).ledger.get()
        assertEquals(0L, runBlocking { store.home().cursor.revision })
        val dark = InstrumentationRegistry.getArguments().getString("theme") == "dark"
        val mode = if (dark) "dark" else "light"
        fun capture(label: String, heading: String) {
            await(hasText(heading)).assertIsDisplayed()
            ui.waitForIdle()
            captureFixtureWindow("$label-$mode")
        }
        await(hasText("Set budget"))
        await(hasContentDescription("Settings")).performClick()
        tap("Appearance")
        tap("Display mode")
        tap(if (dark) "Dark" else "Light")
        await(hasContentDescription("Back")).performClick()
        await(hasContentDescription("Back")).performClick()
        await(hasContentDescription("Back")).performClick()
        await(hasText("Set budget"))
        capture("first-launch", "Set budget")
        ui.onNodeWithText("Restore from backup").assertDoesNotExist()
        ui.onNodeWithText("Fund today from").assertDoesNotExist()
        ui.onNodeWithText("New account").assertDoesNotExist()
        await(hasText("Set budget")).assertIsNotEnabled()
        tap("₱150")
        await(hasText("150") and hasSetTextAction()).assertIsDisplayed()
        await(hasContentDescription("Clear amount")).performClick()
        await(hasText("Set budget")).assertIsNotEnabled()
        await(hasContentDescription("Amount for today (₱)")).performTextReplacement("250+250")
        await(hasText("₱500.00")).assertIsDisplayed()
        capture("fund", "Start today’s budget")
        val before = runBlocking { store.home() }
        assertFalse(before.active)
        await(hasText("Set budget") and hasClickAction()).performScrollTo().performTouchInput { doubleClick() }
        await(hasText("Budget started"))
        await(hasContentDescription("Budget Options"))
        val after = runBlocking { store.home() }
        assertEquals(before.cursor.revision + 1, after.cursor.revision)
        assertEquals(50000L, after.position.available)
        assertTrue(after.position.accounts.isEmpty())
        assertEquals(50000L, after.position.holdings)
        ui.activityRule.scenario.recreate()
        await(hasText("₱500.00")).assertIsDisplayed()
        assertEquals(after.cursor, runBlocking { store.home().cursor })
    }
}
