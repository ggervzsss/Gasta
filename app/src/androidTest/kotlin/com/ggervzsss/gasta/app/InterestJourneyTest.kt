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

    @Test fun validateRatesAndPauseWithoutChangingMoney() {
        show(dark = theme == "dark") { home, _ ->
            // Successful changes return to Account settings and dispose the editor.
            AccountSettings(wallet.id, home, model, back = {}, close = {})
        }
        tap("Interest")
        field("Annual rate (%)", "4.5")
        field("First tier limit (₱)", "10000")
        field("Rate on excess (%)", "2")
        field("Withholding (%)", "101")
        node(hasText("Use these rates from today")).assertIsNotEnabled()
        field("Withholding (%)", "20")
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
