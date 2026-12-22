package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Only runs on an empty, disposable development install. Never clears any ledger. */
@RunWith(AndroidJUnit4::class)
class FirstDayTest {
    companion object {
        @JvmStatic @BeforeClass fun requireIsolatedFixture() {
            requireFixtureDevice()
        }
    }
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun visible(text: String) {
        ui.waitUntil(60000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tap(value: String) {
        visible(value)
        ui.onNode(hasText(value) and hasClickAction()).performClick()
    }

    private fun field(position: Int, value: String) {
        ui.waitUntil(30000) { ui.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size > position }
        ui.onAllNodes(hasSetTextAction())[position].performTextReplacement(value)
    }

    private fun action(description: String) {
        ui.waitUntil(30000) { ui.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithContentDescription(description).performClick()
    }

    @Test fun openingTransferReserveCorrectionAndRestart() {
        assertEquals(expectedTestTarget(), ui.activity.packageName)
        visible("Start today’s budget")
        action("Accounts")
        tap("New")
        field(0, "Wallet")
        field(1, "1000")
        tap("Create account")
        visible("Wallet")
        action("Back")
        tap("Set budget")
        tap("New cash")
        tap("Wallet")
        field(0, "500")
        tap("Review budget")
        tap("Start budget")
        tap("Done")
        visible("₱500.00")
        action("Budget Options")
        tap("Set aside")
        field(0, "Lunch")
        field(1, "100")
        ui.onNode(hasText("Set aside") and hasClickAction()).performClick()
        visible("₱400.00")
        action("Manual Expense")
        tap("5")
        tap("0")
        action("Plus")
        tap("3")
        tap("5")
        tap("Save expense · ₱85.00")
        visible("₱315.00")
        tap("Expense")
        tap("Edit expense")
        field(0, "80")
        tap("Review changes")
        tap("Confirm")
        visible("₱320.00")
        action("Budget Options")
        tap("Lunch")
        tap("Release all")
        visible("₱420.00")
        ui.activityRule.scenario.recreate()
        visible("₱420.00")
        ui.onAllNodesWithText("Expense").assertCountEquals(1)
    }
}
