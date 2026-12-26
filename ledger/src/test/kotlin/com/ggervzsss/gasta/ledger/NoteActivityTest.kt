package com.ggervzsss.gasta.ledger

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class NoteActivityTest {
    private val now = Instant.parse("2027-01-05T12:00:00Z")
    private val journal = Journal("notes")
    private fun entry(action: Action) = Entry(action, now.toEpochMilli(), "Asia/Manila")
    private val note = entry(OpenSheet("Trip", amount = 100000))
    private val funds = entry(External(CASH, 70000, FlowKind.Increase, "Sam"))
    private val contribution = entry(NoteItem(note.id, 70000, "Sam", receipt = funds.id, occurredAt = funds.at))
    private val buy = entry(Purchase(85000, noteCredit = 70000))
    private val item = entry(NoteItem(note.id, 85000, receipt = buy.id, used = 70000, occurredAt = buy.at))
    private fun post(vararg rows: Entry, remove: List<String> = emptyList()) {
        journal.post(Command("notes", journal.cursor.revision, note.day, add = rows.toList(),
            remove = remove, reason = "test"), now)
    }

    @Test fun receivedFundsReducePersonalSpendingOnlyOnce() {
        post(entry(Start(50000)), note, funds, contribution, buy, item)
        val rows = journal.active()
        assertEquals(35000L, journal.cursor.position.cash)
        assertEquals(15000L, rows.map { it.effect.spending }.total())
        assertEquals(85000L, rows.map { it.effect.outflow }.total())
        assertEquals(50000L, rows.map { it.effect.income }.total())
        assertEquals(70000L, PeopleReportBuilder().apply { rows.forEach(::add) }.build().single().cents)
        assertThrows(IllegalArgumentException::class.java) { post(remove = listOf(contribution.id)) }
        assertThrows(IllegalArgumentException::class.java) { post(remove = listOf(buy.id)) }
        assertThrows(IllegalArgumentException::class.java) { post(buy.copy(id = newId())) }
        post(remove = listOf(note.id, contribution.id, item.id))
        assertEquals(15000L, journal.find(buy.id)!!.effect.spending)
    }

    @Test fun cannotReuseOrInventContributions() {
        post(entry(Start(200000)), note, funds, contribution, buy, item)
        val next = buy.copy(id = newId())
        val before = journal.cursor
        assertThrows(IllegalArgumentException::class.java) {
            post(next, entry((item.action as NoteItem).copy(receipt = next.id)))
        }
        assertThrows(IllegalArgumentException::class.java) { post(contribution.copy(id = newId())) }
        assertEquals(before, journal.cursor)
    }

    @Test fun referenceOnlyAndLinkedNotesDoNotMoveFunds() {
        val expense = entry(Purchase(2000))
        post(entry(Start(50000)), expense, note)
        val link = entry(NoteItem(note.id, 2000, receipt = expense.id, occurredAt = expense.at))
        val before = journal.cursor.position
        post(link, entry(NoteItem(note.id, 3000, "Sam", occurredAt = note.at)))
        assertEquals(before, journal.cursor.position)
        assertEquals(0L, journal.dependents(note.id).map { it.entry.action as NoteItem }.noteTotals().available)
        post(remove = listOf(link.id))
        assertNotNull(journal.find(expense.id))
    }

    @Test fun backdatedSpendingProtectsPurchasesBeforeTheNextContribution() {
        val received = contribution.action as NoteItem
        val spent = item.action as NoteItem
        val rows = listOf(received.copy(occurredAt = 100), spent.copy(occurredAt = 200),
            received.copy(occurredAt = 300))
        assertEquals(0L, rows.availableAt(150))
        assertEquals(70000L, rows.availableAt(300))
        assertEquals(0L, rows.availableAt(99))
        assertEquals(70000L, rows.availableAt(Long.MAX_VALUE))
    }
}
