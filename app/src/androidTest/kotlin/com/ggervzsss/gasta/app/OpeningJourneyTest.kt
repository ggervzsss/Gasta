package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import kotlin.time.Duration.Companion.minutes

class OpeningJourneyTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = requireFixtureDevice()
    }

    @get:Rule val ui = createAndroidComposeRule<MainActivity>(ComposeUiTestConfig(testTimeout = 3.minutes))

    private fun await(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(30_000) { ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        return ui.onAllNodes(matcher).onLast()
    }
    private fun tap(label: String) = await(hasText(label) and hasClickAction()).performClick()

    @Test fun fundFromNewAccountReviewWithoutPostingAndSubmitOnce() {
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
        tap(if (dark) "Dark" else "Light")
        await(hasContentDescription("Back")).performClick()
        await(hasContentDescription("Back")).performClick()
        await(hasText("Set budget"))
        capture("first-launch", "Set budget")
        tap("Restore from backup")
        await(hasText("Choose a backup")).assertIsDisplayed()
        capture("restore-entry", "Choose a backup")
        await(hasContentDescription("Back")).performClick()
        assertEquals(0L, runBlocking { store.home().cursor.revision })
        tap("Set budget")
        await(hasText("Start a budget"))
        capture("start", "Start a budget")
        tap("New account")
        await(hasText("Create account"))
        ui.onAllNodes(hasSetTextAction())[0].performTextReplacement("Wallet")
        ui.onAllNodes(hasSetTextAction())[1].performTextReplacement("1000")
        capture("create-account", "New account")
        tap("Create account")
        await(hasText("Wallet · ₱1,000.00"))
        await(hasSetTextAction()).performTextReplacement("500")
        capture("fund", "Start a budget")
        tap("Review budget")
        await(hasText("Start budget"))
        capture("review", "Review budget")
        val before = runBlocking { store.home() }
        assertFalse(before.active)
        assertEquals(100000L, before.position.holdings)
        tap("Keep editing")
        tap("Review budget")
        await(hasText("Start budget") and hasClickAction()).performTouchInput { doubleClick() }
        await(hasText("Budget started"))
        capture("started", "Budget started")
        tap("Done")
        await(hasContentDescription("Budget Options"))
        val after = runBlocking { store.home() }
        assertEquals(before.cursor.revision + 1, after.cursor.revision)
        assertEquals(50000L, after.position.available)
        assertEquals(50000L, after.position.accounts.values.single().balance)
        assertEquals(before.position.holdings, after.position.holdings)
        ui.activityRule.scenario.recreate()
        await(hasText("₱500.00")).assertIsDisplayed()
        assertEquals(after.cursor, runBlocking { store.home().cursor })
    }
}
