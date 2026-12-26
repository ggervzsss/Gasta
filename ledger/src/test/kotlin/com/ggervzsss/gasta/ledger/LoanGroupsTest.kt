package com.ggervzsss.gasta.ledger

import java.time.Instant
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class LoanGroupsTest {
    private val journal = Journal("groups")
    private val now = Instant.parse("2027-01-01T12:00:00Z")
    private val home get() = Dashboard(journal.cursor, "2027-01-01", emptyList())
    private val position get() = home.position

    private fun commit(actions: List<Action>): List<String> {
        val entries = actions.map { Entry(it, now.toEpochMilli(), "Asia/Manila") }
        journal.post(home.command(add = entries), now)
        return entries.map { it.id }
    }

    private fun post(action: Action) = commit(listOf(action)).single()
    private fun borrow(name: String = "Jo") = post(Loan(name, 1000, Direction.IOwe))

    @Test fun changeMembershipAfterRepaymentAndKeepTheOriginalSplitThroughReplay() {
        val oldest = borrow(" jo ")
        val a = borrow()
        val b = borrow()
        val c = borrow()
        val plan = Installments("2027-01-31", 2, 1000)
        post(LoanDates(b, plan))
        val group = post(BundleLoans(listOf(a, b, c)))
        val paid = post(Repay(a, 1200, components = mapOf(a to 1000L, b to 200L)))
        val before = position.loanHistory(journal.active()).getValue(b)
        val change = position.loanGroupChange(group, listOf(b, c, oldest), " Weekend ")
        val event = post(change)
        assertEquals(Effect(), journal.find(event)!!.effect)
        assertTrue(journal.dependents(a).any { it.entry.id == event })
        assertNull(position.debts.getValue(a).bundle)
        assertEquals(0L, position.debts.getValue(a).due)
        assertEquals("Weekend", position.loanGroupNames[group])
        assertEquals(mapOf(oldest to 1000L, b to 200L), position.loanComponents(c).principalParts(1200))
        assertEquals(before.schedule, position.loanHistory(journal.active()).getValue(b).schedule)
        assertEquals(paid, before.schedule.first().allocations.single().receipt)
        commit(position.moveLoan(b, null))
        assertEquals(setOf(oldest, c), position.loanComponents(c).keys)
        assertEquals(800L, position.debts.getValue(b).due)
        assertEquals(plan, position.debts.getValue(b).plan)
        post(position.loanGroupChange(group, listOf(oldest, c), null))
        assertTrue(position.loanGroupNames.isEmpty())
        val restored = Journal("groups")
        val codec = Json { encodeDefaults = true }
        assertFalse(codec.encodeToString(Position.serializer(), Position()).contains("loanGroupNames"))
        for (record in journal.history()) {
            val bytes = codec.encodeToString(Record.serializer(), record)
            restored.post(codec.decodeFromString(Record.serializer(), bytes).command, now)
        }
        assertEquals(journal.cursor, restored.cursor)
        assertEquals(journal.active(), restored.active())
    }

    @Test fun moveBetweenGroupsAndDissolveOnlyTheSourcePair() {
        val a = borrow()
        val b = borrow()
        val c = borrow()
        val d = borrow()
        val source = post(position.loanGroupChange(null, listOf(a, b), "School"))
        val target = post(position.loanGroupChange(null, listOf(c, d), "Travel"))
        post(Repay(a, 500, components = mapOf(a to 500L)))
        val before = position
        commit(position.moveLoan(a, target))
        assertEquals(mapOf(target to "Travel"), position.loanGroupNames)
        assertNull(position.debts.getValue(b).bundle)
        assertEquals(setOf(a, c, d), position.loanComponents(c).keys)
        assertEquals(before.totalOwed(Direction.IOwe), position.totalOwed(Direction.IOwe))
        assertEquals(mapOf(a to 500L, c to 500L), position.loanComponents(a).principalParts(1000))
        assertFalse(position.debts.values.any { it.bundle == source })
        post(position.loanGroupChange(target, emptyList()))
        assertTrue(position.debts.values.all { it.bundle == null })
        assertTrue(position.loanGroupNames.isEmpty())
    }

    @Test fun rejectInvalidMovesWithoutRemovingTheLoanFromItsSource() {
        val a = borrow()
        val b = borrow()
        val c = borrow()
        val d = borrow()
        val source = post(BundleLoans(listOf(a, b)))
        val target = post(BundleLoans(listOf(c, d)))
        val wrong = post(BundleLoans(listOf(borrow("Pat"), borrow("Pat"))))
        val opposite = post(Loan("Jo", 100, Direction.OwedToMe))
        val extra = borrow()
        val stale = position.loanGroupChange(source, listOf(a))
        post(position.loanGroupChange(source, listOf(a, b, extra)))
        post(Repay(b, 1000))
        val before = journal.cursor
        val invalid = listOf(
            position.moveLoan(a, wrong), position.moveLoan(b, target), position.moveLoan(a, "unknown"),
            listOf(stale), listOf(position.loanGroupChange(source, listOf(a, c))),
            listOf(position.loanGroupChange(target, listOf(d, d))),
            listOf(position.loanGroupChange(target, listOf(d, opposite))),
        )
        for (changes in invalid) {
            assertThrows(IllegalArgumentException::class.java) { commit(changes) }
            assertEquals(before, journal.cursor)
        }
    }
}
