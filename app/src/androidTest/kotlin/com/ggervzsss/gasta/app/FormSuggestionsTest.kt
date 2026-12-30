package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.accounts.AccountAction
import com.ggervzsss.gasta.app.accounts.AccountMovement
import com.ggervzsss.gasta.app.budget.TransferPanel
import com.ggervzsss.gasta.app.budget.SetupPanel
import com.ggervzsss.gasta.app.budget.AdjustPanel
import com.ggervzsss.gasta.app.loans.LoanForm
import com.ggervzsss.gasta.app.settings.*
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class FormSuggestionsTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private val dark = theme == "dark"
    private fun prior(days: Int, action: Action, note: String = "", offset: Long = 0L) =
        Entry(action, clock.millis() - days * 86400000L + offset, clock.zone.id, note = note)
    private val bank = prior(6, OpenAccount("Savings", 0))
    private val transfers = listOf(prior(7, OpenAccount("Other", 0)), bank) + (3 downTo 1).flatMap {
        listOf(prior(it, Start(10000)), prior(it, Move(mapOf(CASH to 10000L), bank.id),
            "December ${32 - it} Savings", 1000))
    }
    private val deposits = listOf(bank) + (3 downTo 1).map {
        prior(it, External(bank.id, 2000, FlowKind.Deposit), "Debit cashback")
    }
    private fun use(description: String) = node(hasContentDescription(description)).performScrollTo().performClick()

    @Test fun chooseTransferDetailsThenReviewBeforePosting() {
        show(dark = dark, earlier = transfers) { h, busy -> TransferPanel(h, model, Funds(CASH, null), busy, {}) }
        use("Use suggested destination, Savings")
        node(hasText("January 1 Savings")).performScrollTo()
        captureFixtureWindow("transfer-hints-$theme")
        tap("₱100")
        use("Use suggested note, January 1 Savings")
        node(hasText("₱400.00")).performScrollTo()
        tap("Review transfer")
        node(hasText("Record transfer")).performScrollTo()
        assertEquals(1L, runBlocking { store.home() }.cursor.revision)
        val result = save("Record transfer")
        assertEquals(40000L, result.available)
        assertEquals(40000L, result.balance(bank.id))
        val move = runBlocking { store.read(day, 20) }.single { it.entry.action is Move }
        assertEquals("January 1 Savings", move.entry.note)
    }

    @Test fun depositSuggestionsRespectManualTextAndDismissal() {
        show(dark = dark, earlier = deposits) { h, _ ->
            ApplyPreferences(Appearance(textSize = TextSize.Largest)) {
                AccountMovement(bank.id, AccountAction.Deposit, model, h, {})
            }
        }
        node(hasText("Debit cashback")).performScrollTo()
        captureFixtureWindow("deposit-hints-$theme")
        field("Amount (₱)", "7.50")
        field("Note (optional)", "De")
        use("Dismiss note suggestions")
        ui.onNodeWithText("Debit cashback").assertDoesNotExist()
        field("Note (optional)", "Deposit adjustment")
        assertEquals(6750L, save("Deposit").balance(bank.id))
        val deposit = runBlocking { store.read(day, 20) }.single { it.entry.action is External }
        assertEquals("Deposit adjustment", deposit.entry.note)
    }

    @Test fun disabledAssistanceLeavesManualEntryAvailable() {
        show(dark = dark, earlier = deposits) { h, _ ->
            ApplyPreferences(Appearance(transactionSuggestions = false)) {
                AccountMovement(bank.id, AccountAction.Deposit, model, h, {})
            }
        }
        field("Amount (₱)", "20")
        field("Note (optional)", "De")
        ui.onNodeWithText("Debit cashback").assertDoesNotExist()
        node(hasText("Deposit") and hasClickAction()).assertIsEnabled()
    }

    @Test fun underlineUsualFundingWithoutChoosingOrSavingIt() {
        show(dark = dark, earlier = transfers, openBudget = false) { h, busy -> SetupPanel(model, h, busy, {}) }
        node(hasContentDescription("Frequently used")).assertExists()
        node(hasText("Set budget") and hasClickAction()).assertIsNotEnabled()
        tap("₱150")
        assertEquals(15000L, save("Set budget").available)
    }

    @Test fun keepAdjustmentSuggestionsSeparateFromOtherCashFlows() {
        val history = (3 downTo 1).flatMap {
            listOf(prior(it, Start(0)), prior(it, External(CASH, 2000, FlowKind.Increase), "Travel", 1000),
                prior(it, Purchase(2000), "Other", 2000))
        }
        show(dark = dark, earlier = history) { h, busy -> AdjustPanel(model, h, true, busy, {}) }
        tap("₱20")
        use("Use suggested note, Travel")
        assertEquals(52000L, save("Add to budget").available)
    }

    @Test fun loanAutocompleteRequiresExplicitSelection() {
        show(dark = dark, earlier = (3 downTo 1).map {
            prior(it, Loan("Sam", 2000, Direction.IOwe), "Bus fare")
        }) { h, busy -> LoanForm(h, model, busy, Direction.IOwe, {}) { _, _ -> } }
        tap("Record only")
        field("Borrowed from", "Sa")
        node(hasContentDescription("Borrowed from")).assertTextEquals("Sa")
        use("Use suggested name, Sam")
        field("What was it for? (optional)", "Bu")
        use("Use suggested purpose, Bus fare")
        node(hasContentDescription("What was it for? (optional)")).assertTextEquals("Bus fare")
        assertEquals(1L, runBlocking { store.home() }.cursor.revision)
    }
}
