package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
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
        ui.waitUntil(60000) { ui.onAllNodes(test).fetchSemanticsNodes().size == 1 }
        return ui.onNode(test)
    }
    private fun see(label: String) = node(hasText(label)).assertIsDisplayed()
    private fun button(name: String) = node(hasText(name) and hasClickAction())
    private fun tap(name: String) = button(name).performClick()
    private fun icon(name: String) = node(hasContentDescription(name)).performClick()
    private fun field(index: Int, text: String) {
        ui.waitUntil(30000) { ui.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size > index }
        ui.onAllNodes(hasSetTextAction())[index].performTextReplacement(text)
    }

    @Test fun v14v15v18QuickAddPreservesManualDraftAndDoubleTapsNeverDuplicate() {
        assertEquals(expectedTestTarget(),ui.activity.packageName)
        val store = (ui.activity.application as GastaApplication).ledger.get()
        see("Start today’s budget")
        assertEquals(0L,runBlocking { store.home().cursor.revision })
        tap("Set budget")
        field(0,"500")
        tap("Review budget")
        tap("Start budget")
        tap("Done")
        see("₱500.00")
        icon("Manual Expense")
        tap("8")
        tap("5")
        button("Save expense · ₱85.00").assertIsEnabled()
        icon("Back")
        see("₱500.00")
        icon("Manual Expense")
        tap("Resume draft")
        tap("Manual expense")
        button("Save expense · ₱85.00").assertIsEnabled()
        tap("Quick Add")
        icon("Position 1")
        field(0,"Fare")
        field(1,"15")
        button("Save preset").performScrollTo().performClick()
        see("Pinned presets")
        button("Fare").assertIsDisplayed().performTouchInput { doubleClick() }
        see("₱485.00")
        ui.activityRule.scenario.recreate()
        see("₱485.00")
        icon("Manual Expense")
        tap("Resume draft")
        tap("Manual expense")
        button("Save expense · ₱85.00").performScrollTo().performClick()
        tap("Review expense")
        button("Save expense · ₱85.00").performScrollTo().performTouchInput { doubleClick() }
        see("₱400.00")
        icon("Hide amounts")
        node(hasContentDescription("Show amounts")).assertIsDisplayed()
        ui.onAllNodesWithText("₱",substring = true).assertCountEquals(0)
        ui.activityRule.scenario.recreate()
        icon("Show amounts")
        see("₱400.00")
        runBlocking {
            val h = store.home()
            assertEquals(40000,h.position.available)
            assertEquals(listOf(8500L,1500L),h.recent.filter { it.entry.action is Purchase }.map { it.effect.spending })
            assertEquals(10000,store.report(Period(h.today,h.today)).spending)
            assertNull(h.position.catalog.pins[1])
            assertEquals(h.position.catalog.presets.single().id,h.position.catalog.pins[0])
        }
    }
}
