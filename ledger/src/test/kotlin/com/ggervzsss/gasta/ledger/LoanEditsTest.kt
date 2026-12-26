package com.ggervzsss.gasta.ledger

import java.time.Instant
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class LoanEditsTest {
    private val journal = Journal("loans")
    private val now = Instant.parse("2027-01-01T12:00:00Z")
    private val home get() = Dashboard(journal.cursor, "2027-01-01", emptyList())
    private val debts get() = home.position.debts
    private fun loan(id: String) = home.position.loanHistory(journal.active()).getValue(id)

    private fun post(action: Action): String {
        val entry = Entry(action, now.toEpochMilli(), "Asia/Manila")
        journal.post(home.command(add = listOf(entry)), now)
        return entry.id
    }

    private fun replay() {
        val restored = Journal("loans")
        val json = Json { encodeDefaults = true }
        for (row in journal.history()) {
            val encoded = json.encodeToString(Record.serializer(), row)
            restored.post(json.decodeFromString(Record.serializer(), encoded).command, now)
        }
        assertEquals(journal.active(), restored.active())
        assertEquals(journal.cursor, restored.cursor)
    }

    @Test fun expandAfterPaymentAndRenameWithoutMovingAnyReceipts() {
        fun borrow(name: String = "Jo") = post(Loan(name, 1000, Direction.IOwe))
        val older = borrow(" jo ")
        val a = borrow()
        val b = borrow()
        val bundle = post(BundleLoans(listOf(a, b)))
        val parts = home.position.loanComponents(a).principalParts(1300)
        val paid = post(Repay(a, 1300, components = parts))
        val other = borrow()
        val second = borrow()
        post(BundleLoans(listOf(other, second)))
        val wrong = borrow("Ann")
        val lent = post(Loan("Jo", 500, Direction.OwedToMe))
        val settled = borrow()
        post(Repay(settled, 1000))
        val before = journal.cursor
        for (ids in listOf(listOf(a, older), listOf(a, b), listOf(a, b, other, second),
            listOf(a, b, wrong), listOf(a, b, lent), listOf(a, b, settled), listOf(a, b, older, older))) {
            assertThrows(IllegalArgumentException::class.java) { post(BundleLoans(ids)) }
        }
        assertEquals(before, journal.cursor)
        val ids = listOf(older, a, b)
        post(BundleLoans(ids))
        assertTrue(ids.all { debts.getValue(it).bundle == bundle })
        assertEquals(listOf(older, a, b), home.position.loanComponents(b).keys.toList())
        assertEquals(0L, debts.getValue(a).due)
        assertEquals(700L, debts.getValue(b).due)
        assertEquals(parts, (journal.find(paid)!!.entry.action as Repay).components)
        assertThrows(IllegalArgumentException::class.java) { post(LabelLoans(listOf(a), "Jojo")) }
        post(LabelLoans(ids, "Jojo"))
        assertTrue(ids.all { debts.getValue(it).person == "Jojo" })
        post(BundleLoans(ids, true))
        post(LabelLoans(listOf(b), "Jo"))
        assertNull(debts.getValue(a).bundle)
        val change = journal.find(b)!!.entry.copy(action = Loan("Someone else", 1000, Direction.IOwe))
        assertThrows(IllegalArgumentException::class.java) {
            journal.post(home.command(replace = listOf(change), reason = "Reassign"), now)
        }
        journal.post(home.command(remove = listOf(paid), reason = "Undo"), now)
        assertEquals(1000L, debts.getValue(a).due)
        replay()
    }

    @Test fun correctOriginalAmountAndEqualScheduleThenProtectPaidInstallments() {
        val wallet = post(OpenAccount("Wallet", 0))
        val id = post(Loan("Jo", 3000, Direction.IOwe, wallet))
        post(LoanDates(id, Installments("2027-01-31", 3, 3000)))
        val edits = loan(id).correctedEntries(3300, wallet, now.toEpochMilli(), "Tuition")
        val name = Entry(LabelLoans(listOf(id), "Jojo"), now.toEpochMilli(), "Asia/Manila")
        journal.post(home.command(add = listOf(name), replace = edits, reason = "Correct"), now)
        assertEquals(3300L, home.position.balance(wallet))
        assertEquals("Tuition", loan(id).description)
        assertEquals("Jojo", debts.getValue(id).person)
        assertEquals(listOf(1100L, 1100L, 1100L), loan(id).schedule.map { it.due.planned })
        post(Repay(id, 500, account = wallet))
        assertNotNull(loan(id).principalProblem(3000))
        val invalid = loan(id).correctedEntries(3300, null, now.toEpochMilli(), "New")
        val before = journal.cursor
        assertThrows(IllegalArgumentException::class.java) {
            journal.post(home.command(replace = invalid, reason = "Shortfall"), now)
        }
        assertEquals(before, journal.cursor)
        replay()
    }

    @Test fun labelOnlyOneShareWithoutEditingThePurchase() {
        post(Start(5000))
        val share = PersonAmount("Jo", 2000)
        val expense = post(Purchase(5000, advanced = listOf(share)))
        val before = journal.find(expense)
        post(LabelLoans(listOf(share.id), "Jojo", "Lunch"))
        assertEquals("Lunch", loan(share.id).description)
        assertEquals(before, journal.find(expense))
        assertNotNull(loan(share.id).principalProblem(1900))
        replay()
    }

    @Test fun retimeAnOpeningWithItsInitialScheduleAndKeepTheDueDate() {
        val initial = now.minusSeconds(3600).toEpochMilli()
        val receipt = Entry(Loan("Jo", 100, Direction.IOwe), initial, "Asia/Manila")
        val plan = Installments("2027-02-28", 1, 100)
        val dates = Entry(LoanDates(receipt.id, plan), initial, receipt.zone)
        journal.post(home.command(add = listOf(receipt, dates)), now)
        val changes = loan(receipt.id).correctedEntries(100, null, now.toEpochMilli(), "Bus")
        journal.post(home.command(replace = changes, reason = "Time"), now)
        assertEquals(now.toEpochMilli(), journal.find(dates.id)!!.entry.at)
        assertEquals(plan, debts.getValue(receipt.id).plan)
        replay()
    }
}
