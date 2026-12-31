package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.accounts.*
import com.ggervzsss.gasta.app.payments.billPaymentStep
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class HeldFundsJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private val dark = theme == "dark"
    private val bank = entry(OpenAccount("MariBank", 500000, AccountType.Bank, "MariBank"))
    private val deposit = entry(FundEntry(bank.id, FundKind.Deposit, 1000000, owner = "Parents", purpose = "Household bills"))
    private val purchase = entry(Purchase(800000, emptyMap(), held = HeldShare(deposit.id, bank.id, 800000)))
    private val before = listOf(bank, deposit)
    private val after = before + purchase
    private fun photo(name: String) {
        ui.waitForIdle()
        captureFixtureWindow("held-$name-$theme")
    }
    private fun input(label: String, value: String) {
        field(label, value)
        // Compose can be idle while Android is still resizing the sheet for the IME.
        awaitKeyboardResize()
        ui.waitForIdle()
    }

    private fun click(label: String) = node(hasText(label) and hasClickAction()).performClick()

    @Test fun restoreOldLedgerAndRecoverHeldFundsWithTheirReceiptLinks() {
        show(dark = dark, earlier = listOf(bank), openBudget = false) { _, _ -> }
        runBlocking {
            val backups = LedgerBackups(store, clock)
            val old = store.home()
            val original = backups.exportPortable()
            store.save(old.command(add = listOf(deposit, purchase)))
            val updated = store.home()
            val key = newId().toCharArray()
            try {
                lateinit var rollback: ByteArray
                backups.restore(backups.preview(original, null), original, null, key) {
                    rollback = it.copyOf()
                    rollback
                }
                assertEquals(old.position, store.home().position)
                backups.restore(backups.preview(rollback, key), rollback, key, key) { it }
                assertEquals(updated.position, store.home().position)
                assertEquals(2, store.relatedActivity(setOf(deposit.id)).size)
                assertEquals(Totals(), store.report(day).totals)
                assertTrue(store.dailyLog(day.from).isEmpty())
            } finally {
                key.fill(0.toChar())
            }
        }
    }

    @Test fun accountToFundsAndDetails() {
        show(dark = dark, earlier = before, openBudget = false) { h, busy ->
            var route by remember { mutableIntStateOf(0) }
            if (route == 0) AccountsScreen(h, model, {}, {}, {}, {}, { route = 1 })
            else HeldScreen(bank.id, deposit.id.takeIf { route == 2 }, model, h, busy, {}, { route = 2 }, {}, {})
        }
        node(hasText("Held funds") and hasClickAction())
        photo("account")
        click("Held funds")
        node(hasText("Total held"))
        photo("overview")
        click("Household bills")
        node(hasText("Use funds"))
        photo("detail")
        node(hasContentDescription("Fund options")).performClick()
        click("Make mine")
        input("Amount (₱)", "2000")
        assertEquals(700000, save("Confirm as mine").spendable(bank.id))
    }

    @Test fun depositAndDiscard() {
        show(dark = dark, earlier = listOf(bank), openBudget = false) { h, _ ->
            AccountMovement(bank.id, AccountAction.Deposit, model, h) {}
        }
        click("Held funds")
        input("Amount (₱)", "10000")
        input("From", "Parents")
        input("Purpose (optional)", "Household bills")
        node(hasContentDescription("Close") and hasClickAction()).performClick()
        click("Keep editing")
        photo("deposit")
        val p = save("Record deposit")
        assertEquals(500000, p.spendable(bank.id))
        assertEquals(1500000, p.balance(bank.id))
        assertEquals(Totals(), runBlocking { store.report(day).totals })
    }

    @Test fun largeTextWithALongPurposeAndLargePesoAmount() {
        val title = "Contributions for school supplies, rent and shared household expenses"
        val large = entry(FundEntry(bank.id, FundKind.Deposit, 123456789012, owner = "Family", purpose = title))
        show(dark = dark, earlier = listOf(bank, large), openBudget = false) { h, busy ->
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                HeldScreen(bank.id, null, model, h, busy, {}, {}, {}, {})
            }
        }
        node(hasText(title)).assertIsDisplayed()
        photo("large")
        node(hasText("Mark existing money as held") and hasClickAction()).performScrollTo().assertIsDisplayed()
    }

    @Test fun emptyToMarkedDoesNotDepositTwice() {
        show(dark = dark, earlier = listOf(bank), openBudget = false) { h, busy ->
            HeldScreen(bank.id, null, model, h, busy, {}, {}, {}, {})
        }
        node(hasText("No funds held here"))
        click("Mark existing money as held")
        input("Amount (₱)", "2000")
        input("From", "Shared household contributions for school and utilities")
        val p = save("Mark as held")
        assertEquals(500000, p.balance(bank.id))
        assertEquals(300000, p.spendable(bank.id))
        assertEquals(Totals(), runBlocking { store.report(day).totals })
    }

    @Test fun correctionReplaysTheOriginalDepositWithoutChangingMyMoney() {
        show(dark = dark, earlier = after, openBudget = false) { h, busy ->
            ReceiptPanel(model, h, deposit.id, busy) {}
        }
        node(hasContentDescription("Transaction options")).performClick()
        click("Edit held funds")
        input("Amount (₱)", "11000")
        tap("Review changes")
        val p = save("Confirm")
        assertEquals(500000, p.spendable(bank.id))
        assertEquals(300000, p.held(bank.id))
        assertEquals(800000, p.balance(bank.id))
    }

    @Test fun splitBillInOneBank() {
        val bill = entry(ChangeBill("Electricity", day.from, 450000, true))
        show(dark = dark, earlier = before + bill, openBudget = false) { h, busy ->
            val current = h.position.bills.getValue(bill.id)
            if (current.paid.isEmpty()) billPaymentStep(current, h, model, busy, {}, {}).Show {}
        }
        tap("Payment")
        awaitKeyboardResize()
        tap("Account")
        tap("₱5,000.00 yours")
        node(hasText("Use payment source"))
        photo("source")
        tap("Split")
        input("From held funds (₱)", "4000")
        node(hasText("₱500.00"))
        photo("split")
        tap("Use payment source")
        val p = save("Save payment")
        assertEquals(1050000, p.balance(bank.id))
        assertEquals(450000, p.spendable(bank.id))
        assertEquals(600000, p.held(bank.id))
        assertEquals(50000, runBlocking { store.report(day).spending })
        assertEquals("2027-02-01", p.bills.getValue(bill.id).due)
    }

    @Test fun remainingFunds() {
        show(dark = dark, earlier = after, openBudget = false) { h, busy ->
            FundActionPanel(bank.id, deposit.id, FundKind.Return, model, h, busy) {}
        }
        node(hasText("Record return"))
        photo("return")
        click("Make mine")
        ui.waitForIdle()
        photo("mine")
        click("Return funds")
        val p = save("Record return")
        assertEquals(500000, p.balance(bank.id))
        assertEquals(0, p.held(bank.id))
        assertEquals(Totals(), runBlocking { store.report(day).totals })
    }

    @Test fun heldTransfer() {
        show(dark = dark, earlier = after, openBudget = false) { h, busy ->
            FundActionPanel(bank.id, deposit.id, FundKind.Transfer, model, h, busy) {}
        }
        input("Amount (₱)", "500")
        photo("transfer")
        val p = save("Record transfer")
        assertEquals(150000, p.held(bank.id))
        assertEquals(50000, p.held(wallet.id))
        assertEquals(600000, p.personalHoldings)
        assertEquals(Totals(), runBlocking { store.report(day).totals })
    }

    @Test fun legacyCreditKeepsHeldAndPersonalSharesOnReceipt() {
        val earlier = (before + entry(SetInterest(bank.id, RateTiers(350, 5000000, 350, 2000), true))).map {
            Entry(it.action, it.at - 86400000L, it.zone, it.id)
        }
        val credit = entry(InterestCredit(bank.id, "2026-12-31", 115, HeldShare(deposit.id, bank.id, 77)))
        show(dark = dark, earlier = earlier + credit, openBudget = false) { h, busy ->
            ReceiptPanel(model, h, credit.id, busy) {}
        }
        node(hasText("Held interest")).performScrollTo()
        node(hasText("Your interest")).performScrollTo()
        val p = runBlocking { store.home().position }
        assertEquals(1500115, p.balance(bank.id))
        assertEquals(500038, p.spendable(bank.id))
        assertEquals(38, runBlocking { store.report(day).income })
        runBlocking {
            val backups = LedgerBackups(store, clock)
            val file = backups.exportPortable()
            val add = entry(External(bank.id, 71, FlowKind.Deposit)).copy(note = "Savings Interest")
            store.save(store.home().command(add = listOf(add)))
            lateinit var rollback: ByteArray
            backups.restore(backups.preview(file), file, null, null) {
                rollback = it.copyOf()
                rollback
            }
            assertEquals(p, store.home().position)
            backups.restore(backups.preview(rollback), rollback, null, null) { it }
            assertEquals(1500186, store.home().position.balance(bank.id))
            assertEquals(1000077, store.home().position.held(bank.id))
            assertEquals(38, store.report(day).income)
        }
    }

    @Test fun refundBackToOriginalFund() {
        show(dark = dark, earlier = after, openBudget = false) { h, busy ->
            ReceiptPanel(model, h, purchase.id, busy) {}
        }
        node(hasContentDescription("Expense options")).performClick()
        click("Refund held funds")
        input("Refund (₱)", "500")
        val p = save("Record refund")
        assertEquals(250000, p.held(bank.id))
        assertEquals(500000, p.spendable(bank.id))
        assertEquals(Totals(), runBlocking { store.report(day).totals })
    }
}
