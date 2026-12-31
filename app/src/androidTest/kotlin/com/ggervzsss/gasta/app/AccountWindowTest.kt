package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.view.WindowCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

class AccountWindowTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = returningUserFixture()
    }
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"

    private fun find(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(20_000) { ui.onAllNodes(matcher).fetchSemanticsNodes(false).size == 1 }
        return ui.onNode(matcher)
    }
    private fun icon(name: String) = find(hasContentDescription(name)).performClick()
    private fun tap(label: String) = find(hasText(label) and hasClickAction()).performClick()
    private fun capture(name: String) {
        ui.waitForIdle()
        captureFixtureWindow("account-$name-$theme")
    }

    private fun checkStatusBar(bank: Boolean) {
        ui.waitForIdle()
        val window = ui.activity.window
        ui.waitUntil(5_000) {
            ui.runOnUiThread {
                WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars
            } == (theme == "light" && !bank)
        }
        // Allow Android's icon tint animation to settle before capturing the display.
        awaitKeyboardResize()
    }

    @Test fun cardToStatementAndSheetsWithKeyboard() {
        val store = (ui.activity.application as GastaApplication).ledger.get()
        find(hasText("Set budget"))
        icon("Settings")
        tap("Appearance")
        tap("Display mode")
        tap(if (theme == "dark") "Dark" else "Light")
        icon("Back")
        icon("Back")
        icon("Back")
        find(hasText("Set budget"))
        val before = runBlocking {
            val home = store.home()
            assertEquals(0L, home.cursor.revision)
            val actions = listOf(OpenAccount("GCash", 84000, AccountType.Wallet, "GCash"),
                OpenAccount("Cash wallet", 12000, AccountType.Cash, "Cash wallet"))
            val now = System.currentTimeMillis()
            val accounts = actions.map { Entry(it, now, "Asia/Manila") }
            val deposits = List(16) { index ->
                Entry(External(accounts.first().id, 100, FlowKind.Deposit), now, "Asia/Manila", note = "Top up $index")
            }
            store.save(home.command(add = accounts + deposits))
            store.home().cursor
        }
        icon("Accounts")
        find(hasContentDescription("Open GCash")).assertIsDisplayed()
        checkStatusBar(bank = false)
        capture("deck")
        icon("New account")
        tap("BDO")
        find(hasContentDescription("Nickname (optional)")).performClick()
        awaitKeyboardResize()
        capture("new-ime")
        tap("Change")
        find(hasText("Banks")).assertIsDisplayed()
        awaitKeyboardResize()
        capture("nested")
        tap("MariBank")
        find(hasText("MariBank")).assertIsDisplayed()
        icon("Close")
        tap("Discard")
        awaitKeyboardResize()
        ui.mainClock.autoAdvance = false
        try {
            icon("Open GCash")
            ui.mainClock.advanceTimeBy(32)
            ui.waitForIdle()
            ui.mainClock.advanceTimeBy(96)
            capture("moving")
            ui.mainClock.advanceTimeBy(650)
        } finally {
            ui.mainClock.autoAdvance = true
        }
        find(hasText("Account balance")).assertIsDisplayed()
        checkStatusBar(bank = true)
        capture("statement")
        tap("Deposit")
        find(hasContentDescription("Amount (₱)")).performClick()
        awaitKeyboardResize()
        capture("deposit-ime")
        find(hasContentDescription("Note (optional)")).performScrollTo().performClick()
        awaitKeyboardResize()
        capture("note-ime")
        icon("Close")
        awaitKeyboardResize()
        tap("Transfer")
        find(hasContentDescription("Note (optional)")).performScrollTo().performClick()
        awaitKeyboardResize()
        capture("transfer-ime")
        icon("Close")
        awaitKeyboardResize()
        val list = find(hasScrollToIndexAction())
        list.performScrollToIndex(5)
        checkStatusBar(bank = false)
        ui.onNodeWithText("Account balance").assertIsNotDisplayed()
        capture("scrolled")
        list.performScrollToIndex(0)
        find(hasText("Account balance")).assertIsDisplayed()
        checkStatusBar(bank = true)
        icon("Back")
        find(hasContentDescription("Open GCash")).assertIsDisplayed()
        checkStatusBar(bank = false)
        capture("returned")
        icon("Simple view")
        tap("Cash wallet")
        find(hasText("Balance ₱120.00")).assertIsDisplayed()
        checkStatusBar(bank = true)
        capture("wallet")
        ui.runOnUiThread { ui.activity.onBackPressedDispatcher.onBackPressed() }
        find(hasText("All accounts")).assertIsDisplayed()
        assertEquals(before, runBlocking { store.home().cursor })
    }
}
