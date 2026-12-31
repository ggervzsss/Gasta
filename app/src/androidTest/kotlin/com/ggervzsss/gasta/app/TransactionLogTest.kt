package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.activity.all
import com.ggervzsss.gasta.app.settings.Appearance
import com.ggervzsss.gasta.ledger.*
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

class TransactionLogTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = returningUserFixture()
    }

    @get:Rule val ui = createAndroidComposeRule<MainActivity>(ComposeUiTestConfig(testTimeout = 3.minutes))

    private fun await(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(15_000) { ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        return ui.onAllNodes(matcher).onLast()
    }

    private fun tap(label: String) = await(hasText(label) and hasClickAction()).performClick()

    @Test fun filterInspectAndReturnWithoutChangingTheJournal() {
        val store = (ui.activity.application as GastaApplication).ledger.get()
        val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
        await(hasText("Set budget"))
        await(hasContentDescription("Settings")).performClick()
        ui.onNodeWithText("Hide amounts").assertDoesNotExist()
        tap("Appearance")
        tap("Display mode")
        tap(if (theme == "dark") "Dark" else "Light")
        await(hasContentDescription("Back")).performClick()
        await(hasContentDescription("Back")).performClick()
        await(hasContentDescription("Back")).performClick()
        val before = runBlocking {
            val home = store.home()
            assertEquals(0L, home.cursor.revision)
            val now = Instant.now().toEpochMilli()
            fun row(action: Action, note: String = "") = Entry(action, now, "Asia/Manila", note = note)
            val account = row(OpenAccount("Wallet", 0))
            store.save(home.command(add = listOf(
                account, row(Start(50_000)), row(External(CASH, 4_000, FlowKind.Decrease)),
                row(Purchase(12_000, category = "food"), "Lunch"), row(Move(mapOf(CASH to 6_500L), account.id)),
            )))
            store.home()
        }
        assertTrue(before.recent.none { it.entry.action is OpenAccount })
        assertEquals(1, runBlocking { store.all(Period(before.today, before.today)) }.count { it.entry.action is OpenAccount })
        await(hasText("₱275.00"))
        ui.onNodeWithText("Opened Wallet").assertDoesNotExist()
        tap("Today")
        await(hasText("Transaction log")).assertIsDisplayed()
        await(hasText("Daily budget")).assertIsDisplayed()
        ui.onNodeWithText("Opened Wallet").assertDoesNotExist()
        captureFixtureWindow("activity-$theme")
        tap("Transfers")
        await(hasText("To Wallet")).assertIsDisplayed()
        tap("Expenses")
        await(hasText("Food") and hasText("Lunch")).performClick()
        await(hasText("Paid from")).assertIsDisplayed()
        ui.onNodeWithText("Changes").assertDoesNotExist()
        ui.onNodeWithText("Record refund").assertDoesNotExist()
        captureFixtureWindow("purchase-$theme")
        await(hasContentDescription("Close")).performClick()
        await(hasText("Expenses")).assertIsSelected()
        tap("Budget")
        await(hasText("Decreased budget")).assertIsDisplayed()
        tap("Open History")
        await(hasText("History")).assertIsDisplayed()
        await(hasContentDescription("Back")).performClick()
        await(hasContentDescription("Hide budget amounts")).performClick()
        tap("Today")
        await(hasText("Transaction log"))
        tap("Expenses")
        await(hasText("−₱120.00")).assertIsDisplayed()
        tap("Lunch")
        await(hasText("Paid from")).assertIsDisplayed()
        await(hasContentDescription("Expense options")).assertExists()
        ui.onNodeWithText("Edit expense").assertDoesNotExist()
        ui.onNodeWithText("Amounts hidden").assertDoesNotExist()
        assertEquals(before.cursor, runBlocking { store.home().cursor })
    }
}
