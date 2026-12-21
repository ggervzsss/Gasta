package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LoanTest {
    private class Book {
        var journal = Journal("synthetic")
        var day = LocalDate.of(2027, 1, 1)
        val position get() = journal.cursor.position
        private val zone = ZoneId.of("Asia/Manila")
        private val now get() = day.atTime(12, 0).atZone(zone).toInstant().plusMillis(journal.cursor.sequence)

        fun report(date: LocalDate = day) = journal.active().report(date, date)
        fun due(id: String) = position.debts.getValue(id).due
        fun balance(id: String) = position.balance(id)
        fun add(action: Action) = Command(
            "synthetic", journal.cursor.revision, day.toString(),
            add = listOf(Entry(action, now.toEpochMilli(), zone.id))
        )

        fun correction(id: String, action: Action): Command {
            val original = requireNotNull(journal.find(id)).entry
            return Command("synthetic", journal.cursor.revision, day.toString(),
                replace = listOf(original.copy(action = action)), reason = "Correct purchase")
        }

        fun removal(id: String) = Command(
            "synthetic", journal.cursor.revision, day.toString(), remove = listOf(id), reason = "Undo"
        )

        fun save(command: Command) {
            assertTrue(journal.post(command, now))
            val committed = journal.cursor
            assertFalse(journal.post(command, now))
            assertEquals(committed, journal.cursor)
        }

        fun post(action: Action): String {
            val command = add(action)
            save(command)
            return command.add.single().id
        }

        fun reject(command: Command) {
            val cursor = journal.cursor
            val history = journal.history()
            val active = journal.active()
            assertThrows(IllegalArgumentException::class.java) { journal.post(command, now) }
            assertEquals(cursor, journal.cursor)
            assertEquals(history, journal.history())
            assertEquals(active, journal.active())
        }

        fun replay() {
            val recovered = Journal("synthetic")
            journal.history().forEach { recovered.post(it.command, Instant.ofEpochMilli(it.committedAt)) }
            assertEquals(journal.active(), recovered.active())
            assertEquals(journal.cursor, recovered.cursor)
            journal = recovered
        }
    }

    @Test
    fun v19CollectionsPreserveOwnerSpendingEvenWhenLinkedAfterPurchase() {
        for (attachLater in listOf(false, true)) with(Book()) {
            val wallet = post(OpenAccount("Wallet", 0))
            post(Start(10_000))
            val sam = PersonAmount("Sam", 4_000)
            val dinner = Purchase(10_000, advanced = listOf(sam))
            if (attachLater) {
                val original = post(Purchase(10_000))
                assertEquals(10_000L, report().spending)
                save(correction(original, dinner))
            } else post(dinner)
            assertEquals(0L, position.cash)
            assertEquals(6_000L, report().spending)
            assertEquals(4_000L, due(sam.id))
            post(Repay(sam.id, 1_500, account = wallet))
            assertEquals(2_500L, due(sam.id))
            val collected = post(Repay(sam.id, 2_500, account = CASH))
            assertEquals(0L, due(sam.id))
            assertEquals(2_500L, position.cash)
            assertEquals(1_500L, balance(wallet))
            assertEquals(0L, report().principalPaid)
            assertEquals(4_000L, report().principalReceived)
            assertEquals(6_000L, report().spending)
            save(removal(collected))
            assertEquals(2_500L, due(sam.id))
            assertEquals(0L, position.cash)
            assertEquals(1_500L, report().principalReceived)
            assertEquals(6_000L, report().spending)
        }
    }

    @Test
    fun v21AdjustBorrowingAndContributionThenReverseTheEntireReceipt() = with(Book()) {
        val wallet = post(OpenAccount("Wallet", 50_000))
        post(Start(20_000))
        val sam = PersonAmount("Sam", 8_000)
        val jo = PersonAmount("Jo", 6_000)
        val purchase = Purchase(30_000, mapOf(CASH to 6_000L, wallet to 10_000L), listOf(sam), listOf(jo))
        val original = post(purchase)
        assertEquals(24_000L, report().spending)
        assertEquals(16_000L, report().outflow)
        assertEquals(8_000L, due(sam.id))
        val corrected = purchase.copy(
            borrowed = listOf(sam.copy(cents = 6_000)),
            contributions = listOf(jo.copy(cents = 8_000)),
        )
        save(correction(original, corrected))
        assertEquals(22_000L, report().spending)
        assertEquals(6_000L, due(sam.id))
        assertEquals(14_000L, position.cash)
        assertEquals(40_000L, balance(wallet))
        assertEquals(1, journal.active().count { it.entry.action is Purchase })
        save(removal(original))
        assertEquals(0L, report().spending)
        assertEquals(0L, report().outflow)
        assertEquals(20_000L, position.cash)
        assertEquals(50_000L, balance(wallet))
        assertTrue(position.debts.isEmpty())
    }

    @Test
    fun v23DirectMerchantFundingAndBorrowingIntoWalletAreDistinct() {
        for (direct in listOf(true, false)) with(Book()) {
            val wallet = post(OpenAccount("Wallet", 50_000))
            if (direct) {
                post(Purchase(8_000, emptyMap(), listOf(PersonAmount("Sam", 8_000))))
            } else {
                post(Loan("Sam", 8_000, Direction.IOwe, wallet))
                post(Purchase(8_000, mapOf(wallet to 8_000)))
            }
            assertEquals(50_000L, balance(wallet))
            assertEquals(0L, position.available)
            val sam = position.debts.values.single()
            assertEquals(8_000L, sam.due)
            assertEquals(Direction.IOwe, sam.direction)
            assertEquals(8_000L, report().spending)
            assertEquals(if (direct) 0L else 8_000L, report().inflow)
            assertEquals(if (direct) 0L else 8_000L, report().outflow)
            assertEquals(0L, report().income)
        }
    }

    @Test
    fun v24IndependentRepaymentsAndReversalAfterJournalRecovery() = with(Book()) {
        val wallet = post(OpenAccount("Wallet", 100_000))
        val sam = PersonAmount("Sam", 5_000)
        val jo = PersonAmount("Jo", 6_000)
        val receipt = post(Purchase(
            20_000, mapOf(wallet to 15_000), borrowed = listOf(sam), advanced = listOf(jo)
        ))
        assertEquals(85_000L, balance(wallet))
        assertEquals(14_000L, report().spending)
        assertEquals(receipt, position.debts.getValue(jo.id).origin)
        assertEquals(receipt, position.debts.getValue(sam.id).origin)
        val incoming = post(Repay(jo.id, 2_000, account = wallet))
        val outgoing = post(Repay(sam.id, 1_000, account = wallet))
        reject(removal(receipt))
        replay()
        assertEquals(4_000L, due(sam.id))
        assertEquals(4_000L, due(jo.id))
        assertEquals(86_000L, balance(wallet))
        save(removal(incoming))
        assertEquals(6_000L, due(jo.id))
        assertEquals(4_000L, due(sam.id))
        assertEquals(84_000L, balance(wallet))
        reject(removal(receipt))
        save(removal(outgoing))
        assertEquals(5_000L, due(sam.id))
        assertEquals(14_000L, report().spending)
        assertEquals(85_000L, balance(wallet))
        save(removal(receipt))
        assertTrue(position.debts.isEmpty())
        assertEquals(100_000L, balance(wallet))
        assertEquals(0L, report().spending)
    }

    @Test
    fun recordOnlyRepaymentCannotChangeDirectionDuringCorrection() = with(Book()) {
        val wallet = post(OpenAccount("Wallet", 100_000))
        val sam = PersonAmount("Sam", 5_000)
        val receipt = post(Purchase(20_000, mapOf(wallet to 15_000), borrowed = listOf(sam)))
        post(Repay(sam.id, 1_000))
        reject(correction(receipt, Purchase(20_000, mapOf(wallet to 20_000), advanced = listOf(sam))))
        assertEquals(1_000L, report().principalPaid)
        assertEquals(0L, report().principalReceived)
    }

    @Test
    fun v28CollectOnceByPostingOrLinkingWithoutTouchingEitherDaysCash() {
        for (linked in listOf(false, true)) with(Book()) {
            val wallet = post(OpenAccount("GCash", 1_000))
            val first = day
            post(Start(20_000))
            val jo = PersonAmount("Jo", 8_000)
            post(Purchase(20_000, advanced = listOf(jo)))
            day = day.plusDays(1)
            post(Start(sources = mapOf(wallet to 1_000)))
            val deposit = if (linked) post(External(wallet, 8_000, FlowKind.Deposit)) else null
            val payment = post(Repay(jo.id, 8_000, account = if (linked) null else wallet, link = deposit))
            assertEquals(8_000L, balance(wallet))
            assertEquals(8_000L, report().inflow)
            assertEquals(0L, report().income)
            assertEquals(0L, due(jo.id))
            assertEquals(12_000L, report(first).spending)
            assertEquals(1_000L, position.cash)
            save(removal(payment))
            assertEquals(8_000L, due(jo.id))
            assertEquals(if (linked) 8_000L else 0L, balance(wallet))
            assertEquals(12_000L, report(first).spending)
            assertEquals(1_000L, position.cash)
        }
    }

    @Test
    fun v29PayOrLinkThenRecordOutsideAndRejectRepeatedLink() {
        for (linked in listOf(false, true)) with(Book()) {
            val wallet = post(OpenAccount("Wallet", 10_000))
            val debt = post(Loan("Sam", 8_000, Direction.IOwe))
            val debit = if (linked) post(External(wallet, 3_000, FlowKind.Withdrawal)) else null
            val partial = Repay(debt, 3_000, account = if (linked) null else wallet, link = debit)
            post(partial)
            if (linked) reject(add(partial))
            assertEquals(5_000L, due(debt))
            post(Repay(debt, 5_000))
            assertEquals(0L, due(debt))
            assertEquals(7_000L, balance(wallet))
            assertEquals(3_000L, report().outflow)
            assertEquals(0L, report().spending)
            val receivable = post(Loan("Jo", 8_000, Direction.OwedToMe))
            post(Repay(receivable, 5_000))
            assertEquals(3_000L, due(receivable))
            assertEquals(7_000L, balance(wallet))
            assertEquals(0L, report().income)
            assertEquals(0L, report().inflow)
        }
    }

    @Test
    fun v30UndoClosesOnlyUnpaidAmountAndPreservesTheEarlierCollection() {
        for (gift in listOf(false, true)) with(Book()) {
            val wallet = post(OpenAccount("Wallet", 20_000))
            val jo = PersonAmount("Jo", 8_000)
            post(Purchase(20_000, mapOf(wallet to 20_000), advanced = listOf(jo)))
            post(Repay(jo.id, 3_000, account = wallet))
            val january = day
            day = day.plusMonths(1)
            reject(add(CloseDebt(jo.id, 8_000, gift)))
            val close = post(CloseDebt(jo.id, 5_000, gift))
            assertEquals(0L, due(jo.id))
            assertEquals(if (gift) 5_000L else 0L, report().spending)
            assertEquals(if (gift) 0L else 5_000L, report().loss)
            assertEquals(0L, report().outflow)
            assertEquals(3_000L, balance(wallet))
            save(removal(close))
            assertEquals(5_000L, due(jo.id))
            assertEquals(3_000L, balance(wallet))
            assertEquals(3_000L, report(january).principalReceived)
            assertEquals(12_000L, report(january).spending)
            assertEquals(0L, report().loss)
            assertEquals(0L, report().spending)
        }
    }

    @Test
    fun v31FullAndPartialRefundsRetainPurchaseAndCapOutstandingValue() {
        for (partial in listOf(false, true)) with(Book()) {
            day = LocalDate.of(2027, 1, 28)
            val january = day
            val gcash = post(OpenAccount("GCash", 100_000))
            val wallet = post(OpenAccount("Wallet", 0))
            val receipt = post(Purchase(100_000, mapOf(gcash to 100_000)))
            day = LocalDate.of(2027, 2, 5)
            if (partial) {
                post(Refund(receipt, gcash, 40_000, 40_000))
                reject(add(Refund(receipt, wallet, 60_001, 60_001)))
                post(Refund(receipt, wallet, 60_000, 60_000))
            } else post(Refund(receipt, gcash, 100_000, 100_000))
            reject(add(Refund(receipt, wallet, 1, 1)))
            reject(removal(receipt))
            assertEquals(if (partial) 2 else 1, journal.dependents(receipt).size)
            assertEquals(if (partial) 60_000L else 0L, balance(wallet))
            assertEquals(if (partial) 40_000L else 100_000L, balance(gcash))
            assertEquals(100_000L, report(january).spending)
            assertEquals(0L, report().spending)
            assertEquals(100_000L, report().refund)
            assertEquals(-100_000L, report().net)
            val year = journal.active().report(january, day)
            assertEquals(0L, year.income)
            assertEquals(0L, year.net)
        }
    }

    @Test
    fun v32RefundOwnershipIsIndependentOfTheBalanceCredited() {
        for (mine in listOf(5_000L, 0L, 3_000L, 1_000L)) with(Book()) {
            val wallet = post(OpenAccount("Wallet", 20_000))
            val jo = PersonAmount("Jo", 8_000)
            val receipt = post(Purchase(20_000, mapOf(wallet to 20_000), advanced = listOf(jo)))
            val other = 5_000L - mine
            val shares = if (other > 0) mapOf(jo.id to other) else emptyMap()
            reject(add(Refund(receipt, wallet, 5_000, 1_000, mapOf(jo.id to 3_999))))
            reject(add(Refund(receipt, wallet, 8_001, 0, mapOf(jo.id to 8_001))))
            post(Refund(receipt, wallet, 5_000, mine, shares))
            assertEquals(5_000L, balance(wallet))
            assertEquals(12_000L - mine, report().net)
            assertEquals(8_000L - other, due(jo.id))
            assertEquals(mine, report().refund)
            val excessive = 8_001L - other
            reject(add(Refund(receipt, wallet, excessive, 0, mapOf(jo.id to excessive))))
        }
    }

    @Test
    fun v33RefundBeyondUnpaidShareCreatesPayableAndUndoRestoresOnlyThatShare() {
        for (paid in listOf(6_000L, 8_000L)) with(Book()) {
            val wallet = post(OpenAccount("Wallet", 20_000))
            val jo = PersonAmount("Jo", 8_000)
            val receipt = post(Purchase(20_000, mapOf(wallet to 20_000), advanced = listOf(jo)))
            post(Repay(jo.id, paid, account = wallet))
            val refund = post(Refund(receipt, wallet, 5_000, 0, mapOf(jo.id to 5_000)))
            assertEquals(0L, due(jo.id))
            val payable = position.debts.values.single { it.origin == refund }
            assertEquals(Direction.IOwe, payable.direction)
            assertEquals("Jo", payable.person)
            assertEquals(paid - 3_000L, payable.due)
            assertEquals(paid + 5_000L, balance(wallet))
            assertEquals(12_000L, report().net)
            save(removal(refund))
            assertNull(position.debts.values.find { it.origin == refund })
            assertEquals(8_000L - paid, due(jo.id))
            assertEquals(paid, balance(wallet))
            assertEquals(paid, report().principalReceived)
            assertEquals(12_000L, report().net)
        }
    }
}
