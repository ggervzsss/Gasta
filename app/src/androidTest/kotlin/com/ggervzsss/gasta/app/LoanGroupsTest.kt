package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.loans.LoansScreen
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LoanGroupsTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private fun loan(note: String) = entry(Loan("Jo", 10000, Direction.IOwe)).copy(note = note)
    private val a = loan("Bus tickets")
    private val b = loan("Groceries")
    private val c = loan("Textbooks")
    private val d = loan("Lunch")
    private val pair = entry(SetLoanGroup(null, emptyList(), listOf(a.id, b.id), "Travel"))

    private fun display(vararg extra: Entry) {
        show(earlier = listOf(a, b, c, d) + extra, dark = theme == "dark") { home, busy ->
            Surface { LoansScreen(home, model, busy, {}, {}) }
        }
    }

    private fun options(action: String) {
        node(hasContentDescription("Loan options")).performClick()
        tap(action)
    }

    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("loan-group-$label-$theme")
    }

    @Test fun systemBackLeavesReviewBeforeDiscardingMembership() {
        display(pair)
        tap("Travel · 2 loans")
        tap("Manage")
        tap("Textbooks · Jan 1, 2027")
        tap("Review changes", fixed = true)
        node(hasText("Review loan group")).assertIsDisplayed()
        awaitKeyboardResize()
        val runner = InstrumentationRegistry.getInstrumentation()
        ui.waitUntil(5000) { runner.uiAutomation.rootInActiveWindow?.packageName?.toString() == context.packageName }
        runner.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        node(hasText("Review changes")).assertIsEnabled()
        node(hasText("Textbooks · Jan 1, 2027")).assertIsOn()
        tap("Review changes", fixed = true)
        tap("Back", fixed = true)
        node(hasText("Review changes")).assertIsEnabled()
        node(hasContentDescription("Close")).performClick()
        tap("Discard", fixed = true)
        node(hasText("Travel · 2 loans")).assertExists()
    }

    @Test fun replaceTheFirstMemberThenRemoveOneAndCloseAPair() {
        val paid = entry(Repay(a.id, 12500, components = mapOf(a.id to 10000, b.id to 2500)))
        display(pair, paid)
        tap("Travel · 2 loans")
        tap("Manage")
        tap("Bus tickets · Jan 1, 2027")
        tap("Textbooks · Jan 1, 2027")
        tap("Lunch · Jan 1, 2027")
        node(hasText("₱275.00"))
        capture("manage")
        tap("Review changes", fixed = true)
        node(hasText("Leaving the group"))
        capture("review")
        val revised = save("Save changes", fixed = true)
        assertEquals(setOf(b.id, c.id, d.id), revised.loanComponents(b.id).keys)
        assertNull(revised.debts.getValue(a.id).bundle)
        node(hasText("Travel · 3 loans"))
        tap("Groceries")
        options("Remove from group")
        capture("remove")
        val removed = save("Remove from group")
        assertEquals(7500L, removed.debts.getValue(b.id).due)
        assertNull(removed.debts.getValue(b.id).bundle)
        node(hasText("Travel · 2 loans"))
        tap("Textbooks")
        options("Remove from group")
        node(hasText("This leaves one loan.", substring = true))
        val dissolved = save("Remove from group")
        assertTrue(dissolved.debts.values.all { it.bundle == null })
        assertTrue(dissolved.loanGroupNames.isEmpty())
        node(hasText("Open loans"))
        runBlocking {
            assertEquals(paid, store.detail(paid.id)?.entry)
            assertFalse(store.read(day, 100).any { it.entry.action is SetLoanGroup })
        }
    }

    @Test fun moveBetweenGroupsAndRestoreTheNewTitleWithTheLedger() {
        val other = entry(SetLoanGroup(null, emptyList(), listOf(c.id, d.id), "School"))
        display(pair, other)
        tap("Travel · 2 loans")
        tap("Bus tickets")
        options("Move to another group")
        node(hasText("Confirm group")).assertIsNotEnabled()
        tap("School")
        capture("move")
        val moved = save("Confirm group")
        assertEquals(setOf(a.id, c.id, d.id), moved.loanComponents(a.id).keys)
        assertNull(moved.debts.getValue(b.id).bundle)
        node(hasText("School · 3 loans"))
        options("Edit group")
        field("Group name (optional)", "Campus")
        awaitKeyboardResize()
        val named = save("Save changes")
        assertEquals(mapOf(other.id to "Campus"), named.loanGroupNames)
        assertTrue(named.debts.values.all { it.person == "Jo" })
        node(hasText("Campus · 3 loans"))
        capture("named")
        runBlocking {
            val backups = LedgerBackups(store, clock)
            assertEquals(named, backups.preview(backups.exportPortable()).position)
        }
        node(hasContentDescription("Back")).performClick()
        tap("Groceries")
        tap("Add to group")
        tap("Campus")
        val extended = save("Confirm group")
        assertEquals(4, extended.loanComponents(b.id).size)
        node(hasText("Campus · 4 loans"))
    }
}
