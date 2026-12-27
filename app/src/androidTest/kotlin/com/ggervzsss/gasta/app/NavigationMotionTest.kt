package com.ggervzsss.gasta.app

import android.os.ParcelFileDescriptor
import android.view.KeyEvent
import androidx.activity.BackEventCompat
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

class NavigationMotionTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = returningUserFixture()
    }
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun find(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(20_000) { ui.onAllNodes(matcher).fetchSemanticsNodes().size == 1 }
        return ui.onNode(matcher)
    }
    private fun icon(label: String) = find(hasContentDescription(label)).performClick()
    private fun tap(label: String) = find(hasText(label) and hasClickAction()).performClick()
    private fun frame(step: String, elapsed: Long) {
        ui.mainClock.advanceTimeBy(elapsed)
        ui.waitForIdle()
        ui.onRoot().captureFixture(step)
    }

    @Test fun walkKeepsMovingAcrossExpenseEntryAndSettings() {
        val clock = ui.mainClock
        clock.autoAdvance = false
        try {
            val bird = ui.onNodeWithContentDescription("Greet Gasta mascot")
            ui.waitUntil(20_000) {
                clock.advanceTimeBy(96)
                ui.onAllNodesWithContentDescription("Greet Gasta mascot").fetchSemanticsNodes().size == 1
            }
            fun position() = bird.fetchSemanticsNode().boundsInRoot.left
            val perch = position()
            icon("Walk Gasta mascot with umbrella")
            frame("walk-before-fab", 960)
            val before = position()
            check(before > perch)
            icon("Manual Expense")
            frame("walk-entry", 720)
            icon("Close expense entry")
            frame("walk-after-fab", 304)
            val after = position()
            check(after > before + 10f)
            icon("Settings")
            frame("walk-settings", 1504)
            icon("Back")
            frame("walk-after-settings", 304)
            check(position() >= after - 1f)
            icon("Manual Expense")
            clock.advanceTimeBy(16_000)
            icon("Close expense entry")
            frame("walk-completed", 320)
            check(kotlin.math.abs(position() - perch) < 1f)
        } finally {
            clock.autoAdvance = true
        }
    }

    @Test fun historyUpSystemBackAndPredictiveCancellation() {
        val store = (ui.activity.application as GastaApplication).ledger.get()
        find(hasText("Set budget"))
        val before = runBlocking {
            val home = store.home()
            assertEquals(0L, home.cursor.revision)
            val actions = listOf(Start(50000), Purchase(1500, category = "transport"))
            val now = System.currentTimeMillis()
            store.save(home.command(add = actions.map { Entry(it, now, "Asia/Manila") }))
            store.home().cursor
        }
        find(hasText("View all")).assertIsDisplayed()
        val dispatcher = ui.activity.onBackPressedDispatcher
        val clock = ui.mainClock
        fun beginBack() {
            fun event(progress: Float) = BackEventCompat(480f * progress, 600f, progress, BackEventCompat.EDGE_LEFT)
            ui.runOnUiThread { dispatcher.dispatchOnBackStarted(event(0f)) }
            clock.advanceTimeBy(32)
            ui.runOnUiThread { dispatcher.dispatchOnBackProgressed(event(.48f)) }
        }
        clock.autoAdvance = false
        try {
            frame("home", 64)
            tap("View all")
            frame("forward", 112)
            frame("history", 800)
            icon("Back")
            frame("toolbar", 112)
            frame("toolbar-late", 208)
            ui.onAllNodesWithText("History").assertCountEquals(0)
            find(hasText("View all")).assertIsDisplayed()
            tap("View all")
            clock.advanceTimeBy(850)
            beginBack()
            frame("gesture", 112)
            ui.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
            frame("cancelled", 900)
            find(hasText("History")).assertIsDisplayed()
            beginBack()
            clock.advanceTimeBy(96)
            ui.runOnUiThread { dispatcher.onBackPressed() }
            frame("committed", 850)
            find(hasText("View all")).assertIsDisplayed()
            tap("View all")
            clock.advanceTimeBy(850)
            ui.runOnUiThread { dispatcher.onBackPressed() }
            frame("system", 112)
            clock.advanceTimeBy(208)
            ui.onAllNodesWithText("History").assertCountEquals(0)
            find(hasText("View all")).assertIsDisplayed()
        } finally {
            clock.autoAdvance = true
        }
        // Exercise the platform input path too, independently of the seekable test clock.
        tap("View all")
        find(hasText("History")).assertIsDisplayed()
        ui.waitForIdle()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        find(hasText("View all")).assertIsDisplayed()
        tap("View all")
        icon("Add entry")
        tap("Add expense")
        find(hasContentDescription("Calculate")).assertIsDisplayed()
        ui.onAllNodesWithContentDescription("Back").assertCountEquals(0)
        icon("Close expense entry")
        find(hasText("History")).assertIsDisplayed()
        // Opt in only on gesture-navigation devices with the fixture in the foreground.
        if (InstrumentationRegistry.getArguments().getString("edgeSwipe") == "true") {
            ui.waitForIdle()
            val activity = ui.activity
            val root = activity.window.decorView
            val command = ui.runOnIdle {
                check(root.hasWindowFocus() && activity.packageName == expectedTestTarget())
                // Start inside the gesture inset. Some devices ignore the outermost pixel.
                val x = (5 * root.resources.displayMetrics.density).toInt()
                val y = root.height * 2 / 3
                "input touchscreen swipe $x $y ${root.width / 2} $y 200"
            }
            val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
            val response = ParcelFileDescriptor.AutoCloseInputStream(output)
                .bufferedReader().use { it.readText() }
            assertEquals("Unexpected swipe command output", "", response.trim())
            find(hasText("View all")).assertIsDisplayed()
        } else icon("Back")
        assertEquals(before, runBlocking { store.home().cursor })
    }
}
