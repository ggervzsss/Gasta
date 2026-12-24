package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ggervzsss.gasta.app.settings.Appearance
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Synthetic workflow. Only opt in on a clean isolated test install. */
@RunWith(AndroidJUnit4::class)
class DailyEntryTest {
    companion object {
        @JvmStatic @BeforeClass fun requireIsolatedFixture() {
            requireFixtureDevice()
        }
    }
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun node(test: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(60000) { ui.onAllNodes(test).fetchSemanticsNodes(atLeastOneRootRequired = false).size == 1 }
        return ui.onNode(test)
    }
    private fun see(label: String) = node(hasText(label)).assertIsDisplayed()
    private fun button(name: String) = node(hasText(name) and hasClickAction())
    private fun tap(name: String) = button(name).performClick()
    private fun icon(name: String) = node(hasContentDescription(name)).performClick()
    private fun field(index: Int, text: String) {
        ui.waitUntil(30000) { ui.onAllNodes(hasSetTextAction()).fetchSemanticsNodes(atLeastOneRootRequired = false).size > index }
        ui.onAllNodes(hasSetTextAction())[index].performTextReplacement(text)
    }

    @Test fun v14v15v18QuickAddPreservesManualDraftAndDoubleTapsNeverDuplicate() {
        assertEquals(expectedTestTarget(),ui.activity.packageName)
        val store = (ui.activity.application as GastaApplication).ledger.get()
        val theme = androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("theme") ?: "light"
        fun capture(name: String) {
            ui.waitForIdle()
            captureFixtureWindow("$name-$theme")
        }
        see("Start today’s budget")
        icon("Settings")
        tap("Appearance")
        tap(if (theme == "dark") "Dark" else "Light")
        icon("Back")
        icon("Back")
        see("Start today’s budget")
        assertEquals(0L,runBlocking { store.home().cursor.revision })
        field(0,"500")
        tap("Set budget")
        see("₱500.00")
        icon("Manual Expense")
        tap("8")
        tap("5")
        button("Save expense · ₱85.00").assertIsEnabled()
        icon("Close expense entry")
        see("₱500.00")
        icon("Manual Expense")
        tap("Resume draft")
        button("Manual expense").assertIsDisplayed()
        capture("resume")
        tap("Manual expense")
        button("Save expense · ₱85.00").assertIsEnabled()
        tap("Quick Add")
        icon("Position 1")
        node(hasSetTextAction() and hasContentDescription("Preset name")).performTextReplacement("Fare")
        node(hasSetTextAction() and hasContentDescription("Usual amount")).performTextReplacement("15")
        button("Save preset").performScrollTo().assertIsEnabled().performClick()
        see("Pinned presets")
        button("Fare").assertIsDisplayed().performTouchInput { doubleClick() }
        see("₱485.00")
        button("Undo").assertIsDisplayed()
        capture("quick-notice")
        node(hasText("Quick Add")).assertIsSelected()
        ui.activityRule.scenario.recreate()
        see("₱485.00")
        node(hasText("Quick Add")).assertIsSelected()
        tap("Fare")
        see("₱470.00")
        tap("Manual Entry")
        button("Save expense · ₱85.00").assertIsDisplayed().performClick()
        button("Review expense").assertIsDisplayed()
        capture("balances")
        tap("Review expense")
        button("Save expense · ₱85.00").assertIsDisplayed().performTouchInput { doubleClick() }
        see("Available · ₱385.00")
        capture("manual-notice")
        node(hasText("Manual Entry")).assertIsSelected()
        button("Save expense").assertIsNotEnabled()
        tap("5")
        tap("Save expense · ₱5.00")
        see("Available · ₱380.00")
        button("Save expense").assertIsNotEnabled()
        icon("Close expense entry")
        see("₱380.00")
        icon("Hide budget amounts")
        node(hasContentDescription("Show budget amounts")).assertIsDisplayed()
        ui.onNodeWithText("₱380.00").assertDoesNotExist()
        see("−₱5.00")
        icon("Manual Expense")
        see("Available · ₱380.00")
        icon("Close expense entry")
        tap("View all")
        node(hasContentDescription("Add entry")).assertIsDisplayed()
        see("₱380.00")
        icon("Back")
        icon("Accounts")
        see("Accounts")
        icon("Back")
        node(hasContentDescription("Show budget amounts")).assertIsDisplayed()
        ui.activityRule.scenario.recreate()
        icon("Show budget amounts")
        see("₱380.00")
        runBlocking {
            val h = store.home()
            assertEquals(38000,h.position.available)
            assertEquals(listOf(500L,8500L,1500L,1500L),h.recent.filter { it.entry.action is Purchase }.map { it.effect.spending })
            assertEquals(12000,store.report(Period(h.today,h.today)).spending)
            assertNull(h.position.catalog.pins[1])
            assertEquals(h.position.catalog.presets.single().id,h.position.catalog.pins[0])
        }
    }
}
