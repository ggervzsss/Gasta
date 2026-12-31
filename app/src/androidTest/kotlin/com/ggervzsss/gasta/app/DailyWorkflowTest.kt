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

/** Each test gets a fresh disposable installation. */
class DailyWorkflowTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = returningUserFixture()
    }

    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private fun await(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(20_000) { ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        return ui.onAllNodes(matcher).onLast()
    }
    private fun tap(text: String) = await(hasText(text) and hasClickAction()).performClick()
    private fun icon(label: String) = await(hasContentDescription(label)).performClick()

    @Test fun budgetLogUndoAndStatement() {
        val store = (ui.activity.application as GastaApplication).ledger.get()
        val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
        await(hasText("Set budget"))
        icon("Settings")
        tap("Appearance")
        tap("Display mode")
        tap(if (theme == "light") "Light" else "Dark")
        icon("Back")
        icon("Back")
        icon("Back")
        await(hasText("Set budget"))
        val now = System.currentTimeMillis()
        val bank = Entry(OpenAccount("MariBank", 50000, AccountType.Bank, "MariBank"), now, "Asia/Manila")
        val start = Entry(Start(12000), now - 86400000, "Asia/Manila")
        runBlocking {
            val empty = store.home()
            assertEquals(0L, empty.cursor.revision)
            store.save(empty.command(add = listOf(start, bank)))
        }
        tap("Set today’s budget")
        ui.onNodeWithText("Save all").assertDoesNotExist()
        await(hasContentDescription("Add to your carry-over (₱)")).performTextReplacement("500")
        await(hasText("₱620.00")).performScrollTo()
        captureFixtureWindow("carry-$theme")
        await(hasText("Set budget") and hasClickAction()).performScrollTo().performClick()
        await(hasText("Budget started"))
        await(hasText("₱620.00"))
        ui.waitUntil(10_000) { ui.onAllNodesWithText("Budget started").fetchSemanticsNodes().isEmpty() }
        val before = runBlocking {
            val current = store.home()
            assertEquals(62000L, current.position.available)
            assertTrue(current.position.pending.isEmpty())
            val nowAt = System.currentTimeMillis()
            val meal = Entry(Purchase(6000), nowAt, "Asia/Manila", note = "Breakfast")
            val rows = List(45) { Entry(External(bank.id, 10, FlowKind.Deposit), nowAt, "Asia/Manila") }
            store.save(current.command(add = listOf(meal) + rows))
            store.home()
        }
        assertEquals(3, before.recent.size)
        await(hasText("Breakfast"))
        tap("Today")
        tap("Breakfast")
        icon("Expense options")
        tap("Delete expense")
        await(hasText("Transaction removed"))
        tap("Undo")
        await(hasText("Expense restored"))
        await(hasText("Breakfast"))
        val after = runBlocking { store.home() }
        assertEquals(before.position, after.position)
        assertEquals(before.cursor.revision + 2, after.cursor.revision)
        icon("Close")
        icon("Accounts")
        icon("Open MariBank")
        await(hasText("Account balance"))
        ui.mainClock.advanceTimeBy(500)
        ui.onNodeWithText("Expense restored").assertDoesNotExist()
        captureFixtureWindow("bank-header-$theme")
        icon("Back")
        await(hasText("Recent activity"))
        ui.mainClock.advanceTimeBy(500)
        captureFixtureWindow("bank-return-$theme")
    }
}
