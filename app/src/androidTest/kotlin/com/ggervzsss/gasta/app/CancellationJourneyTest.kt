package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.settings.Appearance
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

class CancellationJourneyTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = returningUserFixture()
    }
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private fun await(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(15_000) { ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        return ui.onAllNodes(matcher).onLast()
    }
    private fun tap(label: String) = await(hasText(label) and hasClickAction()).performClick()
    private fun icon(label: String) = await(hasContentDescription(label)).performClick()

    @Test fun inspectEarlierShortfallAndDismissReturnWithoutPosting() {
        val store = (ui.activity.application as GastaApplication).ledger.get()
        val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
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
            val now = System.currentTimeMillis()
            fun entry(action: Action) = Entry(action, now, "Asia/Manila")
            val wallet = entry(OpenAccount("Wallet", 2000))
            store.save(home.command(add = listOf(
                wallet, entry(Start(10000)), entry(Move(mapOf(CASH to 10000L), wallet.id)),
                entry(Move(mapOf(wallet.id to 1500L), CASH)),
                entry(External(wallet.id, 9000, FlowKind.Withdrawal)),
                entry(External(wallet.id, 9000, FlowKind.Deposit)),
            )))
            store.home()
        }
        icon("Budget Options")
        tap("Cancel today’s budget")
        await(hasText("Budget can’t be cancelled"))
        await(hasText("short by ₱70.00", substring = true)).assertIsDisplayed()
        ui.onAllNodesWithText("Confirm cancellation").assertCountEquals(0)
        captureFixtureWindow("blocked-$theme")
        tap("Withdrawal from Wallet")
        await(hasText("Transaction details")).assertIsDisplayed()
        icon("Close")
        tap("Record return transfer")
        await(hasText("Select the actual return time in today’s budget day."))
        await(hasText("Review transfer")).assertIsNotEnabled()
        captureFixtureWindow("return-$theme")
        icon("Close")
        await(hasText("₱15.00"))
        assertEquals(before.cursor, runBlocking { store.home().cursor })
    }
}
