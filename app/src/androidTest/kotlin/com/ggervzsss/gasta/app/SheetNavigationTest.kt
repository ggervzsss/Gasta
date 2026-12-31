package com.ggervzsss.gasta.app

import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.budget.*
import com.ggervzsss.gasta.app.groups.*
import com.ggervzsss.gasta.app.payments.BillsScreen
import com.ggervzsss.gasta.app.presets.QuickPanel
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.ledger.Group
import org.junit.Assert.*
import org.junit.Test

class SheetNavigationTest : LedgerScreenFixture() {
    private val dark = InstrumentationRegistry.getArguments().getString("theme") == "dark"

    private fun closePanel() = node(hasContentDescription("Close")).performClick()

    private fun enter(label: String, text: String) {
        field(label, text)
        ui.waitForIdle()
        awaitKeyboardResize()
        node(hasContentDescription(label)).assertTextEquals(text)
    }

    @Test fun budgetAdditionSurvivesTransferAndReturn() {
        show(dark = dark) { home, busy -> AdjustPanel(model, home, true, busy) {} }
        enter("Amount", "26")
        enter("Reason (optional)", "Allowance")
        tap("From account")
        node(hasContentDescription("Amount")).assertTextEquals("26")
        node(hasContentDescription("Note (optional)")).assertTextEquals("Allowance")
        closePanel()
        node(hasContentDescription("Reason (optional)")).assertTextEquals("Allowance")
        tap("From account")
        enter("Amount", "32")
        closePanel()
        tap("Discard", true)
        node(hasContentDescription("Amount")).assertTextEquals("26")
        tap("From account")
        tap("Review transfer")
        val result = save("Record transfer")
        assertEquals(52600L, result.available)
        assertEquals(97400L, result.accounts.getValue(wallet.id).balance)
    }

    @Test fun transferOffersCreationOnlyInTheDestinationPicker() {
        show(dark = dark) { h, b -> TransferPanel(h, model, Funds(CASH, null), b, {}) }
        val reverse = node(hasContentDescription("Reverse direction"))
        val from = node(hasContentDescription("From")).fetchSemanticsNode().boundsInRoot
        val to = node(hasContentDescription("To")).fetchSemanticsNode().boundsInRoot
        val switch = reverse.fetchSemanticsNode().boundsInRoot
        assertEquals(from.center.x, switch.center.x, 1f)
        assertTrue(switch.top >= from.bottom && switch.bottom <= to.top)
        captureFixtureWindow("transfer-compact-" + if (dark) "dark" else "light")
        reverse.performClick()
        ui.onNodeWithText("Outside Gasta").assertDoesNotExist()
        ui.onNodeWithText("New account").assertDoesNotExist()
        node(hasContentDescription("To")).performClick()
        node(hasText("Outside Gasta"))
        tap("New account")
        node(hasText("Banks"))
        pressFixtureBack()
        node(hasContentDescription("To"))
        ui.onNodeWithText("Outside Gasta").assertDoesNotExist()
    }

    @Test fun createdWalletBecomesTheDestinationWithoutRecordingTheTransfer() {
        show(dark = dark) { h, b -> TransferPanel(h, model, Funds(CASH, null), b, {}) }
        enter("Amount", "40")
        node(hasContentDescription("To")).performScrollTo().performClick()
        tap("New account")
        tap("GCash")
        node(hasText("Change")).assertIsDisplayed()
        awaitKeyboardResize()
        captureFixtureWindow("transfer-provider-" + if (dark) "dark" else "light")
        val created = save("Create account")
        val wallet = created.accounts.entries.single { it.value.issuer == "GCash" }
        assertEquals(0L, wallet.value.balance)
        assertEquals(50000L, created.available)
        node(hasText("GCash · ₱0.00")).assertExists()
        node(hasContentDescription("Amount")).assertTextEquals("40")
        tap("Review transfer")
        val recorded = save("Record transfer")
        assertEquals(4000L, recorded.accounts.getValue(wallet.key).balance)
        assertEquals(46000L, recorded.available)
    }

    @Test fun switchingTransferModesRetainsTheSplit() {
        show(OpenAccount("Bank", 90000), dark = dark) { h, b -> TransferPanel(h, model, Funds(null, null), b, {}) }
        ui.onNodeWithText("New account").assertDoesNotExist()
        node(hasContentDescription("From")).performScrollTo().performClick()
        tap("Combine balances")
        val input = ui.onAllNodes(hasSetTextAction()).onFirst()
        input.performScrollTo().performTextReplacement("21")
        ui.waitForIdle()
        awaitKeyboardResize()
        node(hasContentDescription("From")).performScrollTo().performClick()
        tap("Wallet")
        node(hasText("Switch back to see your split amounts.")).assertExists()
        closePanel()
        tap("Keep editing", true)
        ui.onNodeWithText("New account").assertDoesNotExist()
        node(hasContentDescription("From")).performScrollTo().performClick()
        tap("Combine balances")
        ui.onAllNodes(hasSetTextAction()).onFirst().assertTextEquals("21")
        tap("Review transfer")
        assertEquals(52100L, save("Record transfer").available)
    }

    @Test fun splitCashAndReverseWithBothFieldsVisible() {
        show(OpenAccount("Bank", 90000), dark = dark) { h, b -> TransferPanel(h, model, Funds(CASH, null), b, {}) }
        node(hasContentDescription("To")).performClick()
        tap("Use several accounts")
        val walletField = "Wallet · ₱1,000.00"
        val bankField = "Bank · ₱900.00"
        enter(walletField, "100")
        enter(bankField, "50")
        node(hasContentDescription("Reverse direction")).performScrollTo().performClick()
        node(hasText("Several balances"))
        node(hasContentDescription(walletField)).assertTextEquals("100")
        node(hasContentDescription("Reverse direction")).performScrollTo().performClick()
        node(hasText("Several accounts"))
        node(hasText("Amounts to")).assertIsDisplayed()
        ui.waitForIdle()
        captureFixtureWindow("distribute-$dark")
        tap("Review transfer")
        node(hasText("To Wallet"))
        node(hasText("To Bank"))
        tap("Keep editing")
        node(hasContentDescription(bankField)).assertTextEquals("50")
        tap("Review transfer")
        val after = save("Record transfer")
        assertEquals(35000L, after.available)
        assertEquals(110000L, after.balance(wallet.id))
        assertEquals(95000L, after.accounts.values.single { it.name == "Bank" }.balance)
        assertEquals(240000L, after.holdings)
    }

    @Test fun combineDailyCashAndAnAccountIntoOneDestination() {
        show(OpenAccount("Bank", 90000), dark = dark) { h, b -> TransferPanel(h, model, Funds(CASH, null), b, {}) }
        node(hasContentDescription("From")).performClick()
        ui.onNodeWithText("Use several accounts").assertDoesNotExist()
        tap("Combine balances")
        enter("Daily cash · ₱500.00", "25")
        enter("Bank · ₱900.00", "15")
        tap("Review transfer")
        node(hasText("From Daily cash"))
        node(hasText("From Bank"))
        val result = save("Record transfer")
        assertEquals(47500L, result.available)
        assertEquals(104000L, result.balance(wallet.id))
        assertEquals(240000L, result.holdings)
    }

    @Test fun reserveRetainsBothAmountsAndChecksBeforeSpending() {
        show(Hold("Fare", 3000), dark = dark) { h, b -> SetAsideScreen(h, model, b, {}, {}, {}) }
        tap("Fare")
        enter("Amount to set aside", "27")
        tap("Top up")
        node(hasContentDescription("Amount to set aside")).assertTextEquals("27")
        tap("Release")
        enter("Amount to release", "12")
        tap("Top up")
        node(hasContentDescription("Amount to set aside")).assertTextEquals("27")
        tap("Spend")
        tap("Keep editing", true)
        tap("Release")
        node(hasContentDescription("Amount to release")).assertTextEquals("12")
        tap("Spend")
        tap("Discard", true)
        node(hasText("Spend from set aside")).assertExists()
    }

    @Test fun closedDayReturnProtectsTheSource() {
        show(dark = dark) { h, _ ->
            var open by remember { mutableStateOf(true) }
            val change = remember {
                ClosedDayChange(h.command(add = listOf(entry(Purchase(2000L)))), h.today, -2000L, 2000L, 0L)
            }
            if (open) ClosedDayPanel(model, h, change, { open = false }, {}) else Text("Returned")
        }
        tap("The transfer was right")
        tap("Wallet")
        tap("I transferred less")
        tap("The transfer was right")
        node(hasText("Review payment")).assertIsEnabled()
        tap("Back to entry")
        tap("Keep editing", true)
        node(hasText("Review payment")).assertIsEnabled()
        closePanel()
        tap("Discard", true)
        node(hasText("Returned")).assertExists()
    }

    @Test fun laterDayStillProtectsEarlierAllocation() {
        show(dark = dark) { h, _ ->
            val change = remember {
                val command = h.command(add = listOf(entry(Purchase(2000L))))
                val second = ClosedDayChange(command, h.today, 2000L, 0L, 2000L)
                ClosedDayChange(command, "2026-12-31", -2000L, 2000L, 0L, second)
            }
            ClosedDayPanel(model, h, change, {}, {})
        }
        tap("The transfer was right")
        tap("Wallet")
        tap("Review payment")
        node(hasText("Extra carry-over")).assertExists()
        tap("Back to entry")
        tap("Keep editing", true)
        node(hasText("Extra carry-over")).assertExists()
    }

    @Test fun paymentSurvivesAmountCancellationAndSave() {
        show(ChangeBill("Membership", "2027-01-02", 7990), dark = dark) { h, b -> BillsScreen(h, model, b, {}, {}) }
        node(hasText("Membership") and hasClickAction()).performClick()
        tap("Record payment")
        tap("Payment")
        tap("Split")
        tap("+ Add source")
        tap("Account")
        tap("Wallet")
        enter("Amount (₱)", "20")
        tap("Add source")
        tap("Apply split")
        enter("Reference (optional)", "January")
        tap("Change this amount")
        closePanel()
        node(hasContentDescription("Reference (optional)")).assertTextEquals("January")
        tap("Change this amount")
        enter("Amount due (₱)", "81")
        save("Save amount")
        node(hasContentDescription("Reference (optional)")).assertTextEquals("January")
        node(hasText("Split · 2 sources")).assertExists()
        val paid = save("Save payment")
        assertEquals(43900L, paid.available)
        assertEquals(98000L, paid.balance(wallet.id))
    }

    @Test fun oneTimeReviewWaitsForDiscard() {
        val preset = Preset("ride", "Ride", 1500)
        val catalog = Catalog(presets = listOf(preset), pins = listOf(preset.id) + List(11) { null })
        show(ChangeCatalog(catalog), dark = dark) { h, b ->
            QuickPanel(h.position, { fail("Unexpected purchase") }, {}, {}, {}, b, review = true)
        }
        node(hasText("Ride")).performClick()
        enter("Amount this time", "33")
        closePanel()
        tap("Keep editing", true)
        node(hasContentDescription("Amount this time")).assertTextEquals("33")
        closePanel()
        tap("Discard", true)
        ui.waitForIdle()
        ui.onNodeWithContentDescription("Amount this time").assertDoesNotExist()
    }

    @Test fun restoredEqualSplitClosesWithoutPrompt() {
        val book = GroupBook(Group("Trip", listOf(Member("You", true), Member("Sam"))))
        show(dark = dark) { _, _ ->
            var open by remember { mutableStateOf(true) }
            if (open) SplitForm(book, 10000, false, book.members.associate { it.id to "" },
                { open = false }) { _, _ -> } else Text("Returned")
        }
        tap("Exact amounts")
        tap("Equally")
        closePanel()
        node(hasText("Returned")).assertExists()
    }

    @Test fun ownerFlagCountsEvenWhenNamesMatch() {
        show(dark = dark) { h, b -> GroupEditor(null, h, model, b, {}, {}) }
        node(hasContentDescription("Include me")).performClick()
        enter("Member 1", "You")
        closePanel()
        tap("Keep editing", true)
        node(hasContentDescription("Include me")).assertIsOff()
    }
}
