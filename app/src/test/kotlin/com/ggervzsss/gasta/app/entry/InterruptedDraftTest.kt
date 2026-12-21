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
    private val session = Drafts(newId(), split, listOf(earlier), true, newId())
    private fun reload(committed: Set<String>): Drafts = runBlocking {
        val raw = Json.encodeToString(session)
        Json.decodeFromString<Drafts>(raw).afterInterruption { it in committed }
    }

    @Test fun v15v18QuickCommitBeforeRefreshLeavesManualReceiptResumable() {
        val restored = reload(setOf(requireNotNull(session.quickOperation)))
        assertNull(restored.working)
        assertFalse(restored.quick)
        assertNull(restored.quickOperation)
        assertEquals(listOf(split,earlier),restored.saved)
        assertEquals(restored,restored.closed())
    }

    @Test fun v15v18InterruptBeforeSaveRestoresCurrentSessionIncludingRetryKey() {
        assertEquals(session,reload(emptySet()))
        assertEquals(listOf(split,earlier),session.closed().saved)
        assertEquals(14000,requireNotNull(reload(emptySet()).working).plan.purchase(20000,"food").personal)
    }

    @Test fun v15v18ManualCommitDoesNotDuplicateTheReceiptAfterProcessDeath() {
        val restored = reload(setOf(split.id,earlier.id))
        assertNull(restored.working)
        assertTrue(restored.saved.isEmpty())
        assertNull(restored.quickOperation)
        assertFalse(restored.quick)
    }
}
