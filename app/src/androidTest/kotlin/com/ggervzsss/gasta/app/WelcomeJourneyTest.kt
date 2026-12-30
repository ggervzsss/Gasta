package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.datastore.preferences.core.edit
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.guide.GuideProgress
import com.ggervzsss.gasta.app.settings.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.time.Duration.Companion.minutes
import org.junit.*
import org.junit.Assert.*

class WelcomeJourneyTest {
    companion object {
        private val args get() = InstrumentationRegistry.getArguments()
        private val theme get() = args.getString("theme") ?: "light"

        @JvmStatic @BeforeClass fun fresh() {
            requireFixtureDevice()
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            runBlocking {
                val prefs = context.preferences
                if (args.getString("fresh") == "true") assertTrue(GuideProgress.read(prefs.data.first()).welcome)
                prefs.edit {
                    GuideProgress(welcome = true).save(it)
                    DisplayPreferences.write(it, Appearance(mode = if (theme == "dark") "Dark" else "Light",
                        textSize = if (args.getString("large") == "true") TextSize.Largest else TextSize.Default))
                }
            }
        }
    }

    @get:Rule val ui = createAndroidComposeRule<MainActivity>(ComposeUiTestConfig(testTimeout = 4.minutes))
    private fun node(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(20_000) { ui.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        return ui.onAllNodes(matcher).onLast()
    }
    private fun see(label: String) = node(hasText(label)).assertExists()
    private fun tap(label: String) {
        val action = node(hasText(label) and hasClickAction())
        if (!action.isDisplayed()) action.performScrollTo()
        action.assertIsDisplayed().performClick()
    }
    private fun icon(label: String) = node(hasContentDescription(label)).performClick()
    private fun capture(name: String) {
        ui.mainClock.advanceTimeBy(750)
        ui.waitForIdle()
        captureFixtureWindow("onboarding-$name-$theme")
    }
    private fun tip(title: String, shot: String? = null) {
        see(title)
        if (shot != null) capture(shot)
        tap("Got it")
        ui.waitUntil(10000) { ui.onAllNodesWithText("Got it").fetchSemanticsNodes().isEmpty() }
    }

    @Test fun practiceTourAndReplayNeverChangeTheLedger() {
        val store = (ui.activity.application as GastaApplication).ledger.get()
        val before = runBlocking { store.home().cursor }
        see("Welcome to Gasta")
        capture("welcome")
        if (args.getString("skip") == "true") {
            tap("Skip")
            see("Start today’s budget")
            ui.activityRule.scenario.recreate()
            see("Start today’s budget")
            icon("Settings")
            tap("About Gasta")
            tap("Restart page tips")
            see("Your day starts here")
            tap("Skip all tips")
            icon("Accounts")
            see("Your first account")
            ui.onAllNodesWithText("Got it").assertCountEquals(0)
            assertEquals(before, runBlocking { store.home().cursor })
            return
        }
        icon("Play with the Gasta bird")
        tap("Let’s try it")
        tap("₱800")
        capture("budget")
        tap("Next")
        tap("Spend ₱60")
        see("₱740 left")
        capture("lunch")
        ui.activityRule.scenario.recreate()
        see("₱740 left")
        tap("Undo lunch")
        see("₱800 left")
        tap("Show me around")
        see("Your day starts here")
        capture("home")
        tap("Next")
        see("Add an expense")
        capture("bird")
        tap("Next")
        tip("Two more shortcuts", "dock")
        icon("Manual Expense")
        tip("Two ways to record", "entry")
        icon("Close expense entry")
        icon("Accounts")
        tip("Add an account", "accounts")
        icon("Back")
        listOf("History" to "Find a day", "Analytics" to "See where it went", "Payments" to "Plan a payment",
            "Loans" to "Keep track of loans", "Groups" to "Split a bill", "Money Notes" to "Remember an amount"
        ).forEach { (page, title) ->
            icon("App Menu")
            tap(page)
            tip(title)
            icon("Back")
        }
        icon("Settings")
        tip("Make Gasta yours")
        listOf("Categories" to "Organize expenses", "Quick Add presets" to "Save a shortcut",
            "Reminders" to "Choose your reminders", "Backup & recovery" to "Keep a copy").forEach { (page, title) ->
            tap(page)
            tip(title)
            icon("Back")
        }
        tap("About Gasta")
        see("Created by ggervzsss")
        capture("about")
        tap("Replay introduction")
        see("Welcome to Gasta")
        tap("Close")
        see("Created by ggervzsss")
        icon("Back")
        icon("Back")
        ui.activityRule.scenario.recreate()
        see("Start today’s budget")
        icon("Accounts")
        see("Your first account")
        ui.onAllNodesWithText("Got it").assertCountEquals(0)
        assertEquals(before, runBlocking { store.home().cursor })
    }
}
