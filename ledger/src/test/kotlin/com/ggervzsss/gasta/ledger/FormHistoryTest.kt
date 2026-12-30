package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.temporal.ChronoUnit
import org.junit.Assert.*
import org.junit.Test

class FormHistoryTest {
    // January 1 at 03:30 still belongs to December 31.
    private val now = Instant.parse("2026-12-31T19:30:00Z")
    private fun row(days: Int, action: Action, text: String = "", delta: Long = 0) = Posted(
        Entry(action, now.minus(days.toLong(), ChronoUnit.DAYS).toEpochMilli(), "UTC", note = text), 1,
        Effect(changes = mapOf("wallet" to delta)),
    )
    private val move = Move(mapOf(CASH to 10000L), "wallet")

    @Test fun datedTransferUsesBudgetDayAndOnlyTheSelectedRoute() {
        val rows = (1..4).map { row(it, move, "December ${31 - it} Savings") }
        val history = FormHistory(rows + row(1, Move(mapOf("wallet" to 2000L), CASH), "Other"), now)
        val hints = history.movements(CASH, "wallet")
        assertEquals("wallet", hints.destination)
        assertEquals(listOf(10000L), hints.amounts)
        assertEquals(4, hints.recurringDays(10000))
        assertEquals(listOf("December 31 Savings"), hints.notes(null, ""))
        assertEquals(emptyList<String>(), history.movements(CASH, "bank").notes(10000, ""))
        val later = FormHistory(rows, now.plusSeconds(1800)).movements(CASH, "wallet")
        assertEquals(listOf("January 1 Savings"), later.notes(10000, "jan"))
        assertTrue(later.notes(10000, "January 1 Savings").isEmpty())
    }

    @Test fun reserveInlineAmountsForADominantRecentRoutine() {
        fun history(rows: List<Posted>) = FormHistory(rows, now).movements(CASH, "wallet")
        val routine = (1..3).map { row(it, move) }
        assertEquals(10000L, history(routine).usualAmount)
        assertNull(history(routine.drop(1)).usualAmount)
        val mixed = history(routine + (4..7).map { row(it, Move(mapOf(CASH to it.toLong()), "wallet")) })
        assertEquals(listOf(10000L), mixed.amounts)
        assertNull(mixed.usualAmount)
        assertNull(history((28..32).map { row(it, move) }).usualAmount)
    }

    @Test fun ignoreOneDayBurstsFutureRowsStaleAmountsAndGeneratedNotes() {
        val rows = listOf(-1, 0, 1, 1, 1, 90, 91).map { row(it, move, "Shopping") }
        val hints = FormHistory(rows, now).movements(CASH, "wallet")
        assertTrue(hints.amounts.isEmpty())
        assertNull(hints.destination)
        assertTrue(hints.notes(10000, "Sh").isEmpty())
        for (note in listOf("December 23 & 24 Savings", "Manual deposit ₱100.00", "December 3 Savings")) {
            val old = FormHistory((1..5).map { row(it, move, note) }, now)
            assertTrue(old.movements(CASH, "wallet").notes(10000, "").isEmpty())
        }
    }

    @Test fun separateBankActivityAndContributionsFromDeposits() {
        val rows = (1..3).flatMap {
            listOf(row(it, External("bank", it.toLong(), FlowKind.Deposit), "Cashback"),
                row(it, External("bank", 100, FlowKind.Interest), "Interest"),
                row(it, External("other", 100, FlowKind.Deposit), "Other"),
                row(it, External("bank", 100, FlowKind.Deposit, "Sam"), "Paid by Sam"))
        }
        val hints = FormHistory(rows, now).movements("bank", null, FlowKind.Deposit)
        assertTrue(hints.amounts.isEmpty())
        assertEquals(listOf("Cashback"), hints.notes(5, ""))
        assertTrue(hints.notes(5, "in").isEmpty())
        assertTrue(hints.notes(500000, "").isEmpty())
    }

    @Test fun preferNewRoutinesAndExcludeSplits() {
        val old = (12..18).map { row(it, Move(mapOf(CASH to 20L), "old")) }
        val split = (1..10).map { row(it, Move(mapOf("bank" to 10L, "wallet" to 5L), "other")) }
        val fresh = (1..10).map { row(it, move) }
        // At ten recent dates the weighted share is still below 70%. One more crosses it.
        assertNull(FormHistory(old + split + fresh, now).movements(CASH, null).destination)
        val history = FormHistory(old + split + fresh + row(11, move), now)
        assertEquals("wallet", history.movements(CASH, null).destination)
        assertNull(history.movements("bank", null).destination)
        assertNull(history.movements(null, "other").destination)
    }

    @Test fun separateLoanDirectionsGroupsAndRepaymentAccounts() {
        val history = FormHistory((1..3).flatMap {
            listOf(row(it, Loan("Sam", 100, Direction.IOwe), "Bus fare"),
                row(it, Loan("Sara", 100, Direction.OwedToMe), "Taxi"),
                row(it, GroupBuy("team", "a", 100, label = "Lunch")),
                row(it, Repay("id", 100, account = "wallet"), delta = -100))
        }, now)
        assertEquals(listOf("Sam"), history.loanNames(Direction.IOwe, "sa"))
        assertEquals(listOf("Bus fare"), history.loanPurposes(Direction.IOwe, "Sam", "bu"))
        assertTrue(history.loanPurposes(Direction.IOwe, "Sara", "bu").isEmpty())
        assertTrue(history.groupDescriptions("other", "").isEmpty())
        assertEquals(listOf("Lunch"), history.groupDescriptions("team", ""))
        assertEquals("wallet", history.repaymentAccount(false))
        assertNull(history.repaymentAccount(true))
    }

    @Test fun openingUsesFreshCashAndReserveKeepsPresetIdentity() {
        val history = FormHistory((1..4).flatMap {
            listOf(row(it, Start(15000)), row(it, Hold("Ride", 2000, "ride")))
        }, now)
        assertEquals(15000L, history.usualOpening())
        assertEquals(listOf("ride"), history.reservedPresets())
        assertNull(FormHistory((1..5).map { row(it, Start(0, mapOf("bank" to 2000L))) }, now).usualOpening())
    }

    @Test fun completeOnlyMatchingFaresAndSuggestOnlyFundedAccounts() {
        val past = (1..4).mapNotNull {
            ExpenseExample.from(row(it, Purchase(2000, mapOf("wallet" to 2000L), category = "transport"), "Bus ride"))
        }
        val catalog = Catalog()
        assertEquals(listOf("Bus ride"), past.completeNote(2000, now, catalog, null, "bU"))
        assertTrue(past.completeNote(3000, now, catalog, null, "bU").isEmpty())
        fun account(balance: Long, archived: Boolean = false) =
            Position(accounts = mapOf("wallet" to Account("Wallet", AccountType.Cash, balance, archived)))
        assertNull(past.suggestAccount(2000, now, account(5000), null, ""))
        assertEquals("wallet", past.suggestAccount(2000, now, account(5000), null, "Bus ride"))
        assertNull(past.suggestAccount(2000, now, account(1000), "transport", ""))
        assertNull(past.suggestAccount(2000, now, account(5000, true), "transport", ""))
    }
}
