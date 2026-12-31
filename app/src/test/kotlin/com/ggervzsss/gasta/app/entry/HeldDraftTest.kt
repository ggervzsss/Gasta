package com.ggervzsss.gasta.app.entry

import com.ggervzsss.gasta.ledger.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class HeldDraftTest {
    private val day = "2027-01-01"
    private val bank = Account("Bank", AccountType.Bank, 1500000)
    private val fund = HeldFund("Parents", "Household bills", mapOf("b" to 1000000L))
    private val pos = Position(accounts = mapOf("b" to bank), funds = mapOf("f" to fund))
    private val home = Dashboard(Cursor("held", position = pos), day, emptyList())
    private val held = HeldShare("f", "b", 0)

    @Test fun presetSourceFollowsTheTypedAmountAndDoesNotRequireADailyBudget() {
        val original = ManualDraft(day, "8000", plan = Plan(null, held = held))
        val draft = Json.decodeFromString<ManualDraft>(Json.encodeToString(original))
        assertEquals(original, draft)
        val review = draft.review(home)
        assertTrue(review.canSubmit)
        assertEquals(held.copy(cents = 800000), review.purchase?.held)
        assertEquals(0L, requireNotNull(review.purchase).personal)
        assertFalse(draft.copy(expression = "10000.01").review(home).canSubmit)
        assertFalse(draft.copy(plan = Plan("b")).review(home).canSubmit)
    }

    @Test fun fixedHeldAmountLeavesOnlyTheRemainderForThePersonalSource() {
        val plan = Plan("b", held = held.copy(cents = 400000))
        val draft = ManualDraft(day, "4500", plan = plan)
        val result = requireNotNull(draft.review(home).purchase)
        assertEquals(mapOf("b" to 50000L), result.sources)
        assertEquals(50000L, result.personal)
        assertFalse(draft.copy(expression = "9000.01").review(home).canSubmit)
        assertFalse(draft.copy(expression = "3999.99").review(home).canSubmit)
    }
}
