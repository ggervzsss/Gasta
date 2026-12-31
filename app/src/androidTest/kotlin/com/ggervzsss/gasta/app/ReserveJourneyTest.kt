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

class ReserveJourneyTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = returningUserFixture()
    }
    @get:Rule val ui = createAndroidComposeRule<MainActivity>(ComposeUiTestConfig(testTimeout = 3.minutes))

    private fun await(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(15_000) { ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        return ui.onAllNodes(matcher).onLast()
    }
    private fun tap(label: String) = await(hasText(label) and hasClickAction()).performClick()
    private fun icon(label: String) = await(hasContentDescription(label)).performClick()

    @Test fun inspectCoverUndoThenSpendCustomMoney() {
        val store = (ui.activity.application as GastaApplication).ledger.get()
        val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
        fun capture(label: String) {
            ui.waitForIdle()
            captureFixtureWindow("$label-$theme")
        }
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
            val catalog = Catalog(presets = listOf(
                Preset("ride", "Transport", 1500, "transport", "Ride home", "transport"),
                Preset("coffee", "Coffee", 4500, "coffee", icon = "coffee"),
                Preset("food", "Lunch", 12000, "food", icon = "food"),
                Preset("water", "Water", 2000, icon = "water"),
                Preset("snack", "Snack", 3000, icon = "snack"),
            ), pins = List(12) { listOf("ride", "coffee", "food", "water", "snack").getOrNull(it) })
            val at = System.currentTimeMillis()
            val actions = listOf(ChangeCatalog(catalog), Start(16500), Hold("Fare", 1000, "ride"),
                Hold("Coffee", 4500, "coffee"), Hold("Mobile load", 3000))
            store.save(home.command(add = actions.map { Entry(it, at, "Asia/Manila") }))
            store.home()
        }
        await(hasText("₱80.00"))
        icon("Budget Options")
        await(hasText("Edit starting budget"))
        capture("options")
        tap("Day summary")
        await(hasText("Starting budget"))
        capture("daily-cash")
        icon("Close")
        tap("Set aside")
        await(hasText("Other purposes"))
        capture("set-aside")
        tap("Coffee")
        await(hasText("Manage money"))
        capture("manage")
        icon("Close")
        icon("Back")
        icon("Manual Expense")
        tap("Quick Add")
        val transport = await(hasText("Transport"))
        ui.onAllNodesWithText("Transport").assertCountEquals(1)
        capture("quick-add")
        transport.performTouchInput { longClick() }
        await(hasText("Ride home"))
        capture("inspect")
        assertEquals(before.cursor, runBlocking { store.home().cursor })
        icon("Close")
        tap("Transport")
        await(hasText("Confirm and use free cash")).performScrollTo().performClick()
        await(hasText("Undo")).performClick()
        await(hasText("₱80.00"))
        assertEquals(before.position, runBlocking { store.home().position })
        await(hasText("Quick Add")).assertIsSelected()
        tap("Mobile load")
        await(hasContentDescription("Amount this time"))
        await(hasSetTextAction()).performTextReplacement("20")
        awaitKeyboardResize()
        await(hasText("Record ₱20.00")).performScrollTo().assertIsDisplayed().assertIsEnabled()
        capture("custom-spend")
        tap("Record ₱20.00")
        await(hasText("Expense saved"))
        await(hasText("Quick Add")).assertIsSelected()
        val after = runBlocking { store.home() }
        assertEquals(8000L, after.position.available)
        assertEquals(6500L, after.position.reserved)
        assertEquals(14500L, after.position.cash)
        assertEquals(2000L, after.recent.single { it.entry.action is Purchase }.effect.spending)
    }
}
