package com.ggervzsss.gasta.app

import androidx.activity.BackEventCompat
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.ledger.*
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

class AccountRevealTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = returningUserFixture()
    }
    private val reduced = InstrumentationRegistry.getArguments().getString("reduced") == "true"
    @get:Rule val ui = createAndroidComposeRule<MainActivity>(ComposeUiTestConfig(
        testTimeout = 4.minutes, effectContext = object : MotionDurationScale {
            override val scaleFactor = if (reduced) 0f else 1f
        },
    ))
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"

    private fun find(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(20_000) { ui.onAllNodes(matcher).fetchSemanticsNodes(false).size == 1 }
        return ui.onNode(matcher)
    }
    private fun icon(name: String) = find(hasContentDescription(name)).performClick()
    private fun tap(label: String) = find(hasText(label) and hasClickAction()).performClick()

    @Test fun openEveryCardAndReverseToTheSameAccount() {
        val store = (ui.activity.application as GastaApplication).ledger.get()
        find(hasText("Set budget"))
        icon("Settings")
        tap("Appearance")
        tap("Display mode")
        tap(if (theme == "dark") "Dark" else "Light")
        icon("Back")
        icon("Back")
        icon("Back")
        val actions = Institution.entries.map { OpenAccount(it.title, 25000, it.kind, it.title) } +
            OpenAccount("Local bank", 20000, AccountType.Bank) +
            OpenAccount("Travel wallet", 15000, AccountType.Wallet)
        val before = runBlocking {
            val home = store.home()
            assertEquals(0L, home.cursor.revision)
            val now = System.currentTimeMillis()
            store.save(home.command(add = actions.map { Entry(it, now, "Asia/Manila") }))
            store.home().cursor
        }
        icon("Accounts")
        for ((index, account) in actions.withIndex()) {
            if (index > 0) icon("Next account")
            val card = "Open " + account.name
            find(hasContentDescription(card)).assertIsDisplayed()
            when (account.name) {
                "MariBank", "Cash wallet" -> checkMotion(card, if (index == 0) "bank" else "cash")
                "GoTyme" -> tap("View all")
                else -> icon(card)
            }
            find(hasText("All activity")).assertIsDisplayed()
            find(hasText(account.name)).assertIsDisplayed()
            icon("Back")
            find(hasContentDescription(card)).assertIsDisplayed()
        }
        assertEquals(before, runBlocking { store.home().cursor })
    }

    private fun checkMotion(card: String, key: String) {
        val clock = ui.mainClock
        val dispatcher = ui.activity.onBackPressedDispatcher
        fun event(fraction: Float) = BackEventCompat(480f * fraction, 600f, fraction, BackEventCompat.EDGE_LEFT)
        fun frame(step: String, duration: Long) {
            clock.advanceTimeBy(duration)
            ui.waitForIdle()
            captureFixtureWindow("reveal-$key-$step-$theme")
        }
        fun panel() = ui.onNodeWithText("All activity").fetchSemanticsNode().boundsInRoot
        clock.autoAdvance = false
        try {
            frame("deck", 64)
            icon(card)
            frame("start", 80)
            frame("middle", 64)
            val moving = panel()
            frame("landing", 80)
            frame("open", 400)
            val resting = panel()
            assertEquals(resting.left, moving.left, 1f)
            if (reduced) assertEquals(resting, moving)
            else assertTrue("Panel must rise into place", moving.top > resting.top)
            ui.runOnUiThread { dispatcher.dispatchOnBackStarted(event(0f)) }
            clock.advanceTimeBy(32)
            ui.runOnUiThread { dispatcher.dispatchOnBackProgressed(event(.55f)) }
            frame("back", 96)
            ui.runOnUiThread { dispatcher.dispatchOnBackCancelled() }
            frame("cancelled", 800)
            assertEquals(resting, panel())
        } finally {
            clock.autoAdvance = true
        }
    }
}
