package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import kotlinx.coroutines.runBlocking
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
            returningUserFixture()
        }
    }
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun visible(text: String) {
        ui.waitUntil(60000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tap(value: String) {
        visible(value)
        val target = ui.onAllNodes(hasText(value) and hasClickAction()).onLast()
        if (value in setOf("Cash wallet", "Create account", "Set budget", "Save changes",
                "Set aside ₱100.00", "Release ₱100.00")) target.performScrollTo()
        target.assertIsDisplayed().assertIsEnabled().performClick()
    }

    private fun field(position: Int, value: String) {
        ui.waitUntil(30000) { ui.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size > position }
        ui.onAllNodes(hasSetTextAction())[position].performTextReplacement(value)
        awaitKeyboardResize()
    }

    private fun action(description: String) {
        ui.waitUntil(30000) { ui.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithContentDescription(description).performClick()
    }

    @Test fun openingTransferReserveCorrectionAndRestart() {
        assertEquals(expectedTestTarget(), ui.activity.packageName)
        visible("Start today’s budget")
        val store = (ui.activity.application as GastaApplication).ledger.get()
        val catalog = runBlocking { store.home().position.catalog }
        assertEquals(13, catalog.categories.size)
        assertEquals(emptyList<String>(), catalog.presets.map { it.id })
        assertEquals(List<String?>(12) { null }, catalog.pins)
        action("Settings")
        visible("13 active")
        tap("Categories")
        visible("Archived (0)")
        visible("Transportation")
        captureFixtureWindow("starter-categories")
        action("Back")
        action("Back")
        action("Accounts")
        action("New account")
        tap("Cash wallet")
        field(0, "Wallet")
        field(1, "1000")
        tap("Create account")
        visible("Wallet")
        action("Back")
        field(0, "500")
        tap("Set budget")
        visible("₱500.00")
        action("Budget Options")
        tap("Set aside")
        tap("Choose a purpose")
        visible("Custom purpose")
        captureFixtureWindow("purpose-picker-light")
        tap("Custom purpose")
        field(0, "Lunch")
        field(1, "100")
        tap("Set aside ₱100.00")
        visible("Lunch")
        action("Back")
        visible("₱400.00")
        action("Manual Expense")
        tap("5")
        tap("0")
        action("Plus")
        tap("3")
        tap("5")
        tap("Save expense · ₱85.00")
        visible("Available · ₱315.00")
        action("Close expense entry")
        visible("₱315.00")
        tap("General")
        action("Expense options")
        tap("Edit expense")
        field(0, "80")
        tap("Save changes")
        visible("₱320.00")
        action("Budget Options")
        tap("Set aside")
        tap("Lunch")
        tap("Release")
        tap("Release all")
        tap("Release ₱100.00")
        visible("Nothing set aside")
        action("Back")
        visible("₱420.00")
        ui.activityRule.scenario.recreate()
        visible("₱420.00")
        ui.onAllNodesWithText("General").assertCountEquals(1)
    }
}
