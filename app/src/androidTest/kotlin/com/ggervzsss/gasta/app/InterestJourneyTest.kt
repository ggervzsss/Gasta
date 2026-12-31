package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.accounts.AccountSettings
import com.ggervzsss.gasta.app.accounts.interestStep
import com.ggervzsss.gasta.app.activity.all
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class InterestJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"

    private fun bank(): String {
        val then = clock.instant().minusSeconds(86400)
        val bank = Entry(OpenAccount("GoTyme", 3650000, AccountType.Bank, "GoTyme"), then.toEpochMilli(), clock.zone.id)
        val plan = Entry(SetInterest(bank.id, RateTiers(100, 5000000, 50, 0), true), bank.at, bank.zone)
        show(earlier = listOf(bank, plan), dark = theme == "dark") { home, _ ->
            interestStep(bank.id, home.position.accounts.getValue(bank.id), home, model, {}).Show {}
        }
        return bank.id
    }

    @Test fun reconcileOnlyTheActualCreditAndKeepItOutOfSpending() {
        val id = bank()
        node(hasText("₱1.00"))
        captureFixtureWindow("estimate-$theme")
        tap("Reconcile bank credit")
        field("Interest actually received (₱)", "0.99")
        node(hasText("−₱0.01")).assertExists()
        tap("Review credit")
        node(hasText("Confirm reconciliation"))
        captureFixtureWindow("review-$theme")
        assertEquals(3650000L, runBlocking { store.home().position.balance(id) })
        val end = save("Confirm reconciliation")
        val account = end.accounts.getValue(id)
        assertEquals(3650099L, account.balance)
        assertEquals("2026-12-31", account.interest?.reconciled)
        assertEquals(0L, runBlocking { store.report(day).spending })
        assertEquals(1, runBlocking { store.all(day) }.count { it.entry.action is InterestCredit })
    }

    @Test fun keepAlreadyRecordedDepositsOutOfNewCredit() {
        val id = bank()
        tap("Reconcile bank credit")
        tap("Already recorded as a deposit")
        tap("Review credit")
        node(hasText("Clear this estimate", substring = true))
        val end = save("Confirm reconciliation")
        assertEquals(3650000L, end.balance(id))
        assertEquals(0L, end.accounts.getValue(id).interest?.estimate)
    }

    @Test fun mariBankTermsAreEditableAndOnlySavedOnConfirmation() {
        val bank = entry(OpenAccount("MariBank", 100_000_000, AccountType.Bank, "MariBank"))
        show(earlier = listOf(bank), dark = theme == "dark") { home, _ ->
            AccountSettings(bank.id, home, model, back = {}, close = {})
        }
        tap("Interest")
        tap("Fill MariBank rates")
        node(hasContentDescription("Annual rate before tax (%)")).assertTextEquals("3.25")
        node(hasContentDescription("First rate applies up to (₱)")).assertTextEquals("1000000.00")
        node(hasContentDescription("Annual rate on excess (%)")).assertTextEquals("3.75")
        node(hasContentDescription("Withholding tax (%)")).assertTextEquals("20.00")
        assertNull(runBlocking { store.home().position.accounts.getValue(bank.id).interest })
        captureFixtureWindow("mari-$theme")
        val result = save("Use these rates from today").accounts.getValue(bank.id)
        assertEquals(RateTiers(325, 100_000_000, 375, 2000), result.interest?.rates)
        assertEquals(100_000_000L, result.balance)
        tap("Interest")
        tap("Review rates")
        field("Annual rate before tax (%)", "3")
        awaitKeyboardResize()
        val update = save("Use these rates from today").accounts.getValue(bank.id)
        assertEquals(300L, update.interest?.rates?.first)
    }

    @Test fun singleRateDoesNotRequireABalanceLimitOrAssumeTax() {
        show(dark = theme == "dark") { home, _ ->
            AccountSettings(wallet.id, home, model, back = {}, close = {})
        }
        tap("Interest")
        field("Annual rate before tax (%)", "4")
        ui.onNodeWithContentDescription("First rate applies up to (₱)").assertDoesNotExist()
        node(hasText("Use these rates from today")).assertIsNotEnabled()
        field("Withholding tax (%)", "0")
        val result = save("Use these rates from today").accounts.getValue(wallet.id)
        assertEquals(400L, result.interest?.rates?.first)
        assertEquals(400L, result.interest?.rates?.excess)
        tap("Interest")
        node(hasText("4.00% on the full balance"))
        tap("Review rates")
        tap("Tiered rates")
        node(hasContentDescription("First rate applies up to (₱)")).assertTextEquals("")
        node(hasText("Use these rates from today")).assertIsNotEnabled()
    }

    @Test fun validateRatesAndPauseWithoutChangingMoney() {
        show(dark = theme == "dark") { home, _ ->
            // Successful changes return to Account settings and dispose the editor.
            AccountSettings(wallet.id, home, model, back = {}, close = {})
        }
        tap("Interest")
        ui.onNodeWithText("Fill MariBank rates").assertDoesNotExist()
        tap("Tiered rates")
        field("Annual rate before tax (%)", "4.5")
        field("First rate applies up to (₱)", "10000")
        field("Annual rate on excess (%)", "2")
        field("Withholding tax (%)", "101")
        node(hasText("Use these rates from today")).assertIsNotEnabled()
        field("Withholding tax (%)", "20")
        node(hasText("20") and hasSetTextAction()).assertIsDisplayed()
        ui.waitForIdle()
        captureFixtureWindow("rates-$theme")
        val result = save("Use these rates from today")
        assertEquals(RateTiers(450,1000000,200,2000), result.accounts.getValue(wallet.id).interest?.rates)
        tap("Interest")
        val paused = save("Pause estimates")
        assertFalse(requireNotNull(paused.accounts.getValue(wallet.id).interest).enabled)
        tap("Interest")
        val resumed = save("Resume estimates")
        assertTrue(requireNotNull(resumed.accounts.getValue(wallet.id).interest).enabled)
        assertEquals(100000L, resumed.balance(wallet.id))
    }
}
