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

    @Test fun savingsInterestIsAnOptionalDepositNoteAndDoesNotChangeHeldMoney() {
        val history = listOf(bank) + (3 downTo 1).map {
            prior(it, External(bank.id, 71, FlowKind.Deposit), "Savings Interest")
        } + prior(1, FundEntry(bank.id, FundKind.Deposit, 500000, owner = "Sam"))
        show(dark = dark, earlier = history, openBudget = false) { h, _ ->
            AccountMovement(bank.id, AccountAction.Deposit, model, h) {}
        }
        field("Amount (₱)", "0.71")
        awaitKeyboardResize()
        use("Use suggested note, Savings Interest")
        node(hasContentDescription("Note (optional)")).assertTextEquals("Savings Interest")
        val result = save("Deposit")
        assertEquals(284L, result.spendable(bank.id))
        assertEquals(500000L, result.held(bank.id))
        val deposit = runBlocking { store.read(day, 20) }.single { it.entry.action is External }
        assertEquals("Savings Interest", deposit.entry.note)
        assertEquals(External(bank.id, 71, FlowKind.Deposit), deposit.entry.action)
    }

    @Test fun chooseTransferDetailsThenReviewBeforePosting() {
        show(dark = dark, earlier = transfers) { h, busy -> TransferPanel(h, model, Funds(CASH, null), busy, {}) }
        use("Use suggested destination, Savings")
        node(hasContentDescription("Use suggested note, January 1 Savings")).performScrollTo()
        node(hasContentDescription("Amount")).assertTextEquals("")
        node(hasContentDescription("Note (optional)")).assertTextEquals("")
        node(hasText("Review transfer") and hasClickAction()).assertIsNotEnabled()
        captureFixtureWindow("transfer-hints-$theme")
        use("Use suggested amount, ₱100")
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
                AccountMovement(bank.id, AccountAction.Deposit, model, h) {}
            }
        }
        node(hasContentDescription("Use suggested amount, ₱20")).performScrollTo()
        captureFixtureWindow("deposit-hints-$theme")
        use("Dismiss suggested amount")
        node(hasContentDescription("Amount (₱)")).assertTextEquals("")
        node(hasText("Deposit") and hasClickAction()).assertIsNotEnabled()
        field("Amount (₱)", "7.50")
        field("Note (optional)", "Deposit adjustment")
        assertEquals(6750L, save("Deposit").balance(bank.id))
        val deposit = runBlocking { store.read(day, 20) }.single { it.entry.action is External }
        assertEquals("Deposit adjustment", deposit.entry.note)
    }

    @Test fun typingOverAPreviewDoesNotCombineValuesOrReviveTheOffer() {
        show(dark = dark, earlier = deposits) { h, _ ->
            AccountMovement(bank.id, AccountAction.Deposit, model, h) {}
        }
        node(hasContentDescription("Use suggested note, Debit cashback")).performScrollTo()
        // Stay within the deposit range that actually offers this note.
        field("Amount (₱)", "25")
        node(hasContentDescription("Use suggested note, Debit cashback")).assertExists()
        field("Note (optional)", "De")
        node(hasContentDescription("Note (optional)")).assertTextEquals("De")
        ui.onNodeWithContentDescription("Use suggested note, Debit cashback").assertDoesNotExist()
        ui.onNodeWithContentDescription("Use suggested amount, ₱20").assertDoesNotExist()
        assertEquals(8500L, save("Deposit").balance(bank.id))
        assertEquals("De", runBlocking { store.read(day, 20) }.single { it.entry.action is External }.entry.note)
    }

    @Test fun unacceptedNoteDoesNotReachTheLedger() {
        show(dark = dark, earlier = deposits) { h, _ ->
            AccountMovement(bank.id, AccountAction.Deposit, model, h) {}
        }
        use("Use suggested amount, ₱20")
        node(hasContentDescription("Use suggested note, Debit cashback")).assertExists()
        assertEquals(8000L, save("Deposit").balance(bank.id))
        assertEquals("", runBlocking { store.read(day, 20) }.single { it.entry.action is External }.entry.note)
    }

    @Test fun competingAmountsStayAsShortcuts() {
        val mixed = deposits + (4..5).map {
            prior(it, External(bank.id, 1500, FlowKind.Deposit), "Rebate")
        }
        show(dark = dark, earlier = mixed) { h, _ ->
            AccountMovement(bank.id, AccountAction.Deposit, model, h) {}
        }
        node(hasText("₱15") and hasClickAction()).assertExists()
        ui.onNodeWithContentDescription("Dismiss suggested amount").assertDoesNotExist()
        tap("₱20")
        node(hasContentDescription("Amount (₱)")).assertTextEquals("20")
    }

    @Test fun disabledAssistanceLeavesManualEntryAvailable() {
        show(dark = dark, earlier = deposits) { h, _ ->
            ApplyPreferences(Appearance(transactionSuggestions = false)) {
                AccountMovement(bank.id, AccountAction.Deposit, model, h) {}
            }
        }
        field("Amount (₱)", "20")
        field("Note (optional)", "De")
        ui.onNodeWithContentDescription("Use suggested note, Debit cashback").assertDoesNotExist()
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
        use("Use suggested amount, ₱20")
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
        node(hasContentDescription("Use suggested name, Sam")).performScrollTo()
        awaitKeyboardResize()
        captureFixtureWindow("name-completion-$theme")
        use("Use suggested name, Sam")
        field("What was it for? (optional)", "Bu")
        use("Use suggested purpose, Bus fare")
        node(hasContentDescription("What was it for? (optional)")).assertTextEquals("Bus fare")
        assertEquals(1L, runBlocking { store.home() }.cursor.revision)
    }
}
