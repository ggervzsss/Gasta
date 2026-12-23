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

    @Test fun keepOldAmountsAndWireFormat() {
        val json = Json { encodeDefaults = true }
        val old = """{"type":"sheet","title":"Trip","portions":[{"person":"A","source":"Wallet","cents":500}],"date":null,"category":null,"archived":false}"""
        val note = json.decodeFromString<Action>(old) as OpenSheet
        assertEquals(500L, note.cents)
        assertEquals(old, json.encodeToString<Action>(note))
    }
}
