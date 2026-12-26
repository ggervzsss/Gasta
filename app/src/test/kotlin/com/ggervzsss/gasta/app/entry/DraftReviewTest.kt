package com.ggervzsss.gasta.app.entry

import com.ggervzsss.gasta.app.design.transactionInstant
import com.ggervzsss.gasta.ledger.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class DraftReviewTest {
    private val zone = ZoneId.of("Asia/Manila")
    private val now = Instant.parse("2026-12-31T20:00:00Z").toEpochMilli()

    @Test fun archivedDraftNeedsAnExplicitChoiceEvenForAPreviousDay() {
        val day = "2027-01-01"
        val position = Position(cashDay = day, cash = 1000, catalog = Catalog().setArchived("food", true))
        val home = Dashboard(Cursor("test", position = position), day, emptyList())
        val draft = ManualDraft(day, "5", category = "food")
        assertFalse(draft.review(home).canSubmit)
        assertFalse(draft.copy(at = now - 60000).review(home).canSubmit)
        assertTrue(draft.copy(category = null).review(home).canSubmit)
        assertTrue(draft.copy(category = "transport").review(home).canSubmit)
    }

    @Test fun draftReviewDistinguishesCashShortfallsFromHistoricalPayments() {
        val day = "2027-01-01"
        val cash = Position(cashDay = day, cash = 500)
        val home = Dashboard(Cursor("test", position = cash), day, emptyList())
        val fare = ManualDraft(day, "2+3")
        assertTrue(fare.review(home).canSubmit)
        val larger = fare.copy(expression = "6")
        assertFalse(larger.review(home).canSubmit)
        assertTrue(larger.review(home).hint.contains("Short by"))
        val prior = larger.copy(at = now - 60_000).review(home)
        assertEquals("2026-12-31", prior.prior)
        assertTrue(prior.canSubmit)
        assertFalse(fare.copy(expression = "").review(home).canSubmit)
    }

    @Test fun keepOriginalMinuteAndOfferANewYearChoice() {
        val earlier = transactionInstant("2027-01-01", "3", "59", false, zone, now)
        val today = transactionInstant("2027-01-01", "4", "00", false, zone, now)
        assertEquals("2026-12-31", budgetDay(earlier).toString())
        assertEquals("2027-01-01", budgetDay(today).toString())
        val draft = ManualDraft("2026-12-31", "8+5", startedAt = earlier.toEpochMilli())
        val restored = Json.decodeFromString<ManualDraft>(Json.encodeToString(draft))
        assertEquals(earlier.toEpochMilli(), restored.earlierTime("2027-01-01"))
        assertNull(restored.earlierTime("2026-12-31"))
        assertEquals("8+5", restored.expression)
        val old = Json.decodeFromString<ManualDraft>("""{"day":"2026-12-31","expression":"13","id":"draft"}""")
        assertNull(old.startedAt)
        assertTrue(old.balances.isEmpty())
    }

    @Test fun rejectImpossibleOrFutureTimes() {
        for ((date,h,m) in listOf(
            Triple("2027-01-01","4","01"), Triple("2026-02-29","11","10"),
            Triple("2026-03-30","13","20"), Triple("2026-03-30","11","60"),
        )) assertThrows(IllegalArgumentException::class.java) { transactionInstant(date,h,m,false,zone,now) }
        assertThrows(IllegalArgumentException::class.java) {
            transactionInstant("2026-03-08","2","30",false,ZoneId.of("America/New_York"),now)
        }
        assertEquals(Instant.parse("2026-12-30T16:00:00Z"),
            transactionInstant("2026-12-31","12","00",false,zone,now))
        assertEquals(Instant.parse("2026-12-31T04:00:00Z"),
            transactionInstant("2026-12-31","12","00",true,zone,now))
    }

    @Test fun onlyReviewChangesToSourcesUsedByTheDraft() {
        val old = Position(cashDay = "2027-01-01", cash = 10000, accounts = mapOf(
            "bank" to Account("Bank", AccountType.Bank, 2500),
            "other" to Account("Wallet", AccountType.Wallet, 5500)))
        val draft = ManualDraft("2027-01-01", "65", plan = Plan(portions = mapOf("bank" to "20")))
            .reviewBalances(old)
        assertTrue(draft.changedBalances(old.copy(accounts = old.accounts - "other")).isEmpty())
        val after = old.copy(cash = 4500, accounts = old.accounts - "bank")
        assertEquals(mapOf(CASH to 10000L, "bank" to 2500L), draft.changedBalances(after))
        assertEquals("65", draft.reviewBalances(after).expression)
        assertTrue(draft.reviewBalances(after).changedBalances(after).isEmpty())
    }
}
