package com.ggervzsss.gasta.app

import com.ggervzsss.gasta.app.design.savedMessage
import com.ggervzsss.gasta.app.receipts.isSimpleExpense
import com.ggervzsss.gasta.ledger.*
import org.junit.Assert.*
import org.junit.Test

class DailyActivityTest {
    @Test fun keepDailyMoneyAndExcludeAccountAdministration() {
        val keep = listOf(
            Start(0), Claim("2026-12-31", CASH, 1500), Purchase(100), Purchase(1200, billCycle = "bill:2027-01"),
            External(CASH, 200, FlowKind.Increase), External(CASH, 100, FlowKind.Decrease),
            External("bank", 900, FlowKind.OutsideTransfer), Move(mapOf(CASH to 500L), "bank"),
            Hold("Fare", 500), Refill("hold", 100), Release("hold"),
            Loan("Pat", 300, Direction.IOwe), Repay("loan", 200), CloseDebt("loan", 100, false),
        )
        keep.forEach { assertTrue(it.toString(), it.inDailyLog()) }
        val hide = listOf(
            OpenAccount("Wallet", 10000), UpdateAccount("wallet", "Cash", false), ChangeCatalog(Catalog()),
            External("bank", 400, FlowKind.Deposit), External("bank", 400, FlowKind.Withdrawal),
            External("bank", 100, FlowKind.Interest),
        )
        hide.forEach { assertFalse(it.toString(), it.inDailyLog()) }
    }

    @Test fun saveFeedbackUsesTheMainActionAndKeepsFinancialDetailsPrivate() {
        val home = Dashboard(Cursor(newId()), "2027-01-01", emptyList())
        fun label(vararg actions: Action) = home.command(add = actions.map {
            Entry(it, 1800000000000L, "Asia/Manila", note = "private note")
        }).savedMessage()
        assertEquals("Budget started", label(Claim("2026-12-31", "wallet", 1500), Start(300)))
        assertEquals("Carry-over updated", label(Claim("2026-12-31", CASH, 100)))
        assertEquals("Account added", label(OpenAccount("Private", 10000)))
        assertEquals("Expense saved", label(Purchase(7500)))
        assertEquals("Payment recorded", label(Purchase(900, billCycle = "bill:2027-01")))
        assertEquals("Budget updated", label(External(CASH, 100, FlowKind.Decrease)))
        assertEquals("Transfer recorded", label(Move(mapOf(CASH to 100L), "wallet")))
        assertTrue(Purchase(900).isSimpleExpense())
        assertFalse(Purchase(900, billCycle = "bill:2027-01").isSimpleExpense())
        assertFalse(Purchase(900, reserve = "lunch", reservedCents = 900).isSimpleExpense())
    }
}
