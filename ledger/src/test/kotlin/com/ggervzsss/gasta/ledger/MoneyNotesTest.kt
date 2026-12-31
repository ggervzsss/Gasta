package com.ggervzsss.gasta.ledger

import java.time.Instant
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class MoneyNotesTest {
    @Test fun amountOnlyBreakdownPinsAndRemovalStayOutsideTheLedger() {
        val journal = Journal(newId())
        val now = Instant.parse("2027-01-01T12:00:00Z")
        fun home() = Dashboard(journal.cursor, "2027-01-01", emptyList())
        fun row(action: Action) = Entry(action, now.toEpochMilli(), "Asia/Manila")
        val note = row(OpenSheet("", amount = 4000, pinned = true))
        journal.post(home().command(add = listOf(row(Start(10000)), note)), now)
        val previous = home().position
        fun edit(value: OpenSheet) = journal.post(home().command(replace = listOf(note.copy(action = value)),
            reason = "Edit note"), now)
        val split = OpenSheet("Gift", listOf(Portion("You", "", 2500, true), Portion("Mel", "", 1500)),
            amount = 4000, description = "For Sam")
        assertThrows(IllegalArgumentException::class.java) { edit(split.copy(amount = 3000)) }
        assertThrows(IllegalArgumentException::class.java) { edit(OpenSheet("", amount = 0)) }
        assertEquals(previous, home().position)
        edit(split)
        assertEquals(2500L, home().position.sheets.getValue(note.id).mine)
        edit(split.copy(archived = true))
        journal.post(home().command(remove = listOf(note.id), reason = "Delete note"), now)
        assertEquals(previous.copy(sheets = emptyMap()), home().position)
        assertEquals(0L, journal.active().map { it.effect.spending }.total())
    }

    @Test fun flagChangesKeepGroupActivityAndMatchFullReplay() {
        val now = Instant.parse("2027-01-01T12:00:00Z")
        val journal = Journal(newId())
        fun home() = Dashboard(journal.cursor, "2027-01-01", emptyList())
        fun row(action: Action) = Entry(action, now.toEpochMilli(), "Asia/Manila")
        val member = Member("Ana", true)
        val guest = Member("Sam")
        val group = Group("Trip", listOf(member, guest))
        val note = OpenSheet("Gift", amount = 5000)
        val trip = row(group)
        val gift = row(note)
        val buy = row(GroupBuy(trip.id, member.id, 5000))
        val seed = listOf(row(Start(9000)), gift, trip, buy, row(Purchase(500, category = "food")))
        journal.post(home().command(add = seed), now)
        val before = journal.cursor
        val edits = listOf(gift.copy(action = note.copy(pinned = true, archived = true)),
            trip.copy(action = group.copy(archived = true)))
        for (edit in edits) {
            val change = home().command(replace = listOf(edit), reason = "Archive")
            val old = requireNotNull(journal.find(edit.id))
            val fast = requireNotNull(change.organizationChange(journal.cursor, old))
            assertNull(change.copy(remove = listOf(buy.id)).organizationChange(journal.cursor, old))
            assertNull(change.copy(replace = listOf(edit.copy(note = "Other"))).organizationChange(journal.cursor, old))
            assertTrue(journal.post(change, now))
            assertFalse(journal.post(change, now))
            assertEquals(fast.cursor, journal.cursor)
        }
        val expected = seed.map { entry -> edits.find { it.id == entry.id } ?: entry }
        val replay = Journal(before.generation)
        replay.post(Dashboard(replay.cursor, home().today, emptyList()).command(add = expected), now)
        assertEquals(replay.active(), journal.active())
        assertEquals(replay.cursor.copy(revision = journal.cursor.revision), journal.cursor)
        assertEquals(before.position.holdings, journal.cursor.position.holdings)
    }

    @Test fun keepOldAmountsAndWireFormat() {
        val json = Json { encodeDefaults = true }
        val old = """{"type":"sheet","title":"Trip","portions":[{"person":"A","source":"Wallet","cents":500}],"date":null,"category":null,"archived":false}"""
        val note = json.decodeFromString<Action>(old) as OpenSheet
        assertEquals(500L, note.cents)
        assertEquals(old, json.encodeToString<Action>(note))
    }
}
