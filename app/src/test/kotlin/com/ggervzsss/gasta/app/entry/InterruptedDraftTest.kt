package com.ggervzsss.gasta.app.entry

import com.ggervzsss.gasta.ledger.newId
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class InterruptedDraftTest {
    private val split = ManualDraft("2027-01-01", "100+100", "food", "Lunch", 123L,
        Plan(portions = mapOf("wallet" to "90"),
            people = listOf(Part(Role.Borrow,"Sam","50"),Part(Role.Advance,"Jo","60"))))
    private val earlier = ManualDraft("2026-12-31","18")
    private val session = Drafts(newId(), split, true, newId(), 123L)
    private fun reload(committed: Set<String>): Drafts = runBlocking {
        val raw = Json.encodeToString(session).dropLast(1) + ""","saved":[${Json.encodeToString(earlier)}]}"""
        sessionJson.decodeFromString<Drafts>(raw).afterInterruption { it in committed }
    }

    @Test fun v15v18QuickCommitBeforeRefreshLeavesManualReceiptResumable() {
        val restored = reload(setOf(requireNotNull(session.quickOperation)))
        assertEquals(split, restored.working)
        assertNotEquals(session.quickOperation, restored.quickOperation)
        assertNull(restored.quickTime)
    }

    @Test fun confirmedDiscardLeavesNoClosedReceiptOrTime() {
        assertEquals(Drafts(session.generation, null), session.closed())
        assertFalse(session.closed().hasInput)
        val empty = ManualDraft("2027-01-01")
        assertFalse(session.copy(working = empty, quickTime = null).hasInput)
        assertTrue(session.copy(working = empty).hasInput)
        assertFalse(session.copy(working = empty.copy(at = 1), initialTime = 1, quickTime = null).hasInput)
        listOf(empty.copy(expression = "1+"), empty.copy(note = "Lunch"), empty.copy(at = 1),
            empty.copy(category = "food"), empty.copy(plan = Plan("other"))).forEach {
            assertTrue(session.copy(working = it, quickTime = null).hasInput)
        }
    }

    @Test fun v15v18InterruptBeforeSaveRestoresCurrentSessionIncludingRetryKey() {
        assertEquals(session,reload(emptySet()))
        assertEquals(14000,requireNotNull(reload(emptySet()).working).plan.purchase(20000,"food").personal)
    }

    @Test fun v15v18ManualCommitDoesNotDuplicateTheReceiptAfterProcessDeath() {
        val restored = reload(setOf(split.id,earlier.id))
        assertNull(restored.working)
        assertNull(restored.quickOperation)
        assertFalse(restored.quick)
    }
}
