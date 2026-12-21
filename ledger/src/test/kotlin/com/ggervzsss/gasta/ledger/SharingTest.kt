package com.ggervzsss.gasta.ledger

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class SharingTest {
    private val now = Instant.parse("2027-01-03T08:30:00Z")
    private val date = budgetDay(now).toString()

    private fun Journal.add(action: Action): String {
        val e = Entry(action, now.toEpochMilli(), "Asia/Manila")
        val cmd = Command(cursor.generation, cursor.revision, date, add = listOf(e))
        assertTrue(post(cmd, now))
        assertFalse(post(cmd, now))
        return e.id
    }
    private fun Journal.undo(id: String) {
        val cmd = Command(cursor.generation, cursor.revision, date, remove = listOf(id), reason = "Undo")
        post(cmd, now)
    }

    @Test fun v11NotesAndThirdPartyPaymentsCannotMoveWallet() {
        val j = Journal(newId())
        val wallet = j.add(OpenAccount("Wallet", 100000))
        j.add(OpenSheet("Lunch", listOf(Portion("Jo", "Wallet", 5000), Portion("Sam", "Cash", 5000))))
        val people = listOf(Member("Ana"), Member("Jo"), Member("Sam"))
        val group = j.add(Group("Trip", people))
        j.add(GroupBuy(group, people.last().id, 10000))
        val book = j.cursor.position.groups.getValue(group)
        assertEquals(listOf(3334L, 3333L, 3333L), book.share().values.toList())
        val payments = book.suggestions()
        assertEquals(2, payments.size)
        for (pay in payments) {
            val row = Settlement(group, pay.from, pay.to, pay.cents)
            assertThrows(IllegalArgumentException::class.java) { j.add(row.copy(account = wallet)) }
            j.add(row)
        }
        assertTrue(j.cursor.position.groups.getValue(group).balances().values.all { it == 0L })
        assertEquals(100000, j.cursor.position.holdings)
        assertEquals(0, j.active().map { it.effect.spending }.total())
    }

    @Test fun v34NewLinkAndRecordOnlyBothDirectionsAndUndo() {
        for (receiving in listOf(true, false)) for (method in listOf("record", "new", "link")) {
            val j = Journal(newId())
            val wallet = j.add(OpenAccount("Wallet", 100000))
            val owner = Member("Me", true)
            val friend = Member("Jo")
            val group = j.add(Group("Lunch", listOf(owner, friend)))
            j.add(GroupBuy(group, if (receiving) owner.id else friend.id, 100000))
            val item = j.cursor.position.groups.getValue(group).suggestions().single()
            assertEquals(50000, item.cents)
            val link = if (method == "link") j.add(External(wallet, 50000,
                if (receiving) FlowKind.Deposit else FlowKind.Withdrawal)) else null
            val row = Settlement(group, item.from, item.to, 50000, wallet.takeIf { method == "new" }, link)
            val id = j.add(row)
            assertTrue(j.cursor.position.groups.getValue(group).suggestions().isEmpty())
            val moved = if (receiving) 150000L else 50000L
            assertEquals(if (method == "record") 100000L else moved, j.cursor.position.balance(wallet))
            if (link != null) assertThrows(IllegalArgumentException::class.java) { j.undo(link) }
            j.undo(id)
            assertEquals(if (link != null) moved else 100000L, j.cursor.position.balance(wallet))
            val next = Settlement(group, item.from, item.to, item.cents)
            assertNull(next.link)
            assertNull(next.account)
            j.add(next)
            assertEquals(if (link != null) moved else 100000L, j.cursor.position.balance(wallet))
        }
    }
}
