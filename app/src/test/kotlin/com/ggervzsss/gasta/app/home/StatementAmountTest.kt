package com.ggervzsss.gasta.app.home

import com.ggervzsss.gasta.app.activity.activityAmount
import com.ggervzsss.gasta.app.activity.activityTitle
import com.ggervzsss.gasta.ledger.*
import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class StatementAmountTest {
    private val now = Instant.parse("2027-01-01T12:00:00Z")
    private val ledger = Journal(newId())
    private fun save(action: Action): Posted {
        val e = Entry(action, now.toEpochMilli(), "Asia/Manila")
        ledger.post(Dashboard(ledger.cursor, e.day, emptyList()).command(add = listOf(e)), now)
        return checkNotNull(ledger.find(e.id))
    }
    private val wallet = save(OpenAccount("Wallet",100000)).entry.id

    @Test fun fundingAndReturnsReflectTheSelectedSide() {
        val start = save(Start(2500,mapOf(wallet to 50000L)))
        val back = save(Move(mapOf(CASH to 12000L),wallet))
        val position = ledger.cursor.position
        assertEquals("+₱525.00",start.activityAmount()?.text())
        assertEquals("−₱500.00",start.activityAmount(wallet)?.text())
        assertEquals("To daily cash",start.activityTitle(position,wallet))
        assertEquals("−₱120.00",back.activityAmount(CASH)?.text())
        assertEquals("+₱120.00",back.activityAmount(wallet)?.text())
        assertEquals("From Daily cash",back.activityTitle(position,wallet))
        assertEquals(62000,position.balance(wallet))
    }

    @Test fun sharedReceiptShowsOnlyTheMatchingDebitOnEachStatement() {
        save(Start(50000))
        val receipt = save(Purchase(20000,mapOf(CASH to 6000L,wallet to 9000L),
            borrowed = listOf(PersonAmount("Sam",5000)),advanced = listOf(PersonAmount("Jo",6000))))
        assertEquals("−₱150.00",receipt.activityAmount()?.text())
        assertEquals("−₱90.00",receipt.activityAmount(wallet)?.text())
        assertEquals("−₱60.00",receipt.activityAmount(CASH)?.text())
        assertNull(receipt.activityAmount("unrelated"))
        assertEquals(14000,receipt.effect.spending)
        assertEquals(91000,ledger.cursor.position.balance(wallet))
    }

    @Test fun nonCashRepaymentShowsFullAmountWithoutMovingWallet() {
        val loan = save(Loan("Sam", 10000, Direction.IOwe))
        val payment = save(Repay(loan.entry.id, 10000, 250))
        assertEquals("₱102.50", payment.activityAmount()?.text())
        assertNull(payment.activityAmount(wallet))
        assertEquals(250L, payment.effect.spending)
    }
}
