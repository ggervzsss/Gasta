package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.loans.LoansScreen
import com.ggervzsss.gasta.app.receipts.receiptDetails
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LoanEditingTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"

    private fun display(vararg events: Entry) {
        show(earlier = events.toList(), dark = theme == "dark") { home, busy ->
            Surface { LoansScreen(home, model, busy, {}, {}) }
        }
    }

    private fun options(action: String) {
        node(hasContentDescription("Loan options")).performClick()
        tap(action)
    }

    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("loan-$label-$theme")
    }

    @Test fun addToPartlySettledGroupRenameAndEditOneMember() {
        fun borrow(purpose: String) = entry(Loan("Jo", 10000, Direction.IOwe)).copy(note = purpose)
        val first = borrow("Lunch")
        val next = borrow("Bus tickets")
        val extra = borrow("Textbooks")
        val group = entry(BundleLoans(listOf(first.id, next.id)))
        val paid = entry(Repay(first.id, 12000, components = mapOf(first.id to 10000, next.id to 2000)))
        display(first, next, extra, group, paid, entry(Loan("Pat", 12000, Direction.IOwe)))
        tap("2 loans")
        tap("Manage")
        node(hasText("Review changes")).assertIsNotEnabled()
        tap("Textbooks · Jan 1, 2027")
        capture("choose")
        tap("Review changes", fixed = true)
        node(hasText("1. Lunch · Jan 1, 2027"))
        capture("review")
        val extended = save("Save changes", fixed = true)
        assertEquals(group.id, extended.debts.getValue(extra.id).bundle)
        assertEquals(3, extended.loanComponents(first.id).size)
        node(hasText("3 loans"))
        capture("members")
        options("Edit group")
        field("Borrowed from", "Jo Santos")
        awaitKeyboardResize()
        val renamed = save("Save changes")
        assertTrue(renamed.loanComponents(first.id).values.all { it.person == "Jo Santos" })
        tap("Bus tickets")
        options("Edit loan")
        capture("edit")
        field("What was it for? (optional)", "Airport bus")
        field("Amount (₱)", "10")
        node(hasText("Save changes")).assertIsNotEnabled()
        field("Amount (₱)", "120")
        awaitKeyboardResize()
        val edited = save("Save changes")
        assertEquals(10000L, edited.debts.getValue(next.id).due)
        assertEquals(0L, edited.debts.getValue(first.id).due)
        node(hasText("Airport bus"))
        node(hasContentDescription("Back")).performClick()
        node(hasText("3 loans"))
        capture("updated")
        runBlocking {
            assertEquals(paid, store.detail(paid.id)?.entry)
            val backups = LedgerBackups(store, clock)
            assertEquals(edited, backups.preview(backups.exportPortable()).position)
        }
    }

    @Test fun editAnIndividualLoanAndKeepItsDueDate() {
        val loan = entry(Loan("Sam", 25000, Direction.OwedToMe)).copy(note = "School")
        display(loan, entry(LoanDates(loan.id, Installments("2027-01-31", 1, 25000))))
        tap("Owed to me")
        tap("School")
        options("Edit loan")
        node(hasText("Save changes")).assertIsNotEnabled()
        field("Lent to", "Sam Lee")
        field("Amount (₱)", "300")
        awaitKeyboardResize()
        val revised = save("Save changes").debts.getValue(loan.id)
        assertEquals("Sam Lee", revised.person)
        assertEquals(30000L, revised.due)
        assertEquals(Installments("2027-01-31", 1, 30000), revised.plan)
    }

    @Test fun removingARenamedLoanAlsoRemovesOnlyItsLabels() {
        val a = entry(Loan("Jo", 12000, Direction.IOwe))
        val b = entry(Loan("Jo", 20000, Direction.IOwe))
        val name = entry(LabelLoans(listOf(a.id), "Jo Santos"))
        display(a, b, name, entry(LabelLoans(listOf(b.id), "Jo Brown")))
        node(hasText("Jo Santos"))
        runBlocking {
            val home = store.home()
            val receipt = requireNotNull(store.receiptDetails(a.id, home.position))
            assertEquals(listOf(name.id), receipt.loanLabels)
            store.save(home.command(remove = listOf(a.id) + receipt.loanLabels, reason = "Remove entry"))
            assertEquals("Jo Brown", store.home().position.debts.values.single().person)
        }
    }
}
