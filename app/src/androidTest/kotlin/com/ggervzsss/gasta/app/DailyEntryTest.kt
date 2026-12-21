package com.ggervzsss.gasta.app

import android.os.Build
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Called before JUnit creates a MainActivity rule. Never launch the displayed ledger by accident. */
internal fun requireFixtureDevice() {
    val arguments = InstrumentationRegistry.getArguments()
    check(arguments.getString("disposable") == "Gasta" && Build.HARDWARE in listOf("ranchu", "goldfish")) {
        "This test needs a clean disposable Gasta emulator and -e disposable Gasta."
    }
}

/** Synthetic workflow. Only opt in on a newly created Gasta test emulator, never a phone. */
@RunWith(AndroidJUnit4::class)
class DailyEntryTest {
    companion object {
        @JvmStatic @BeforeClass fun requireIsolatedEmulator() {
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
        assertEquals("com.ggervzsss.gasta.app.debug",ui.activity.packageName)
        val store = (ui.activity.application as GastaApplication).ledger.get()
        see("No budget yet")
        assertEquals(0L,runBlocking { store.home().cursor.revision })
        tap("Set today’s budget")
        field(0,"500")
        tap("Start budget")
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
        icon("Position 2")
        field(0,"Fare")
        field(1,"15")
        button("Save preset").performScrollTo().performClick()
        see("Pinned · 1/12")
        button("Fare").assertIsDisplayed().performTouchInput { doubleClick() }
        see("₱485.00")
        ui.activityRule.scenario.recreate()
        see("₱485.00")
        icon("Manual Expense")
        tap("Resume draft")
        tap("Manual expense")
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
            assertNull(h.position.catalog.pins[0])
            assertEquals(h.position.catalog.presets.single().id,h.position.catalog.pins[1])
        }
    }
}
