package com.ggervzsss.gasta.ledger

import java.time.Instant
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class PeopleTest {
    private val now = Instant.parse("2027-01-02T06:00:00Z")
    private val journal = Journal("people")
    private fun post(action: Action): String {
        val row = Entry(action, now.toEpochMilli(), "Asia/Manila")
        journal.post(Dashboard(journal.cursor, row.day, emptyList()).command(add = listOf(row)), now)
        return row.id
    }
    private fun report() = PeopleTotals(PeopleReportBuilder().apply {
        journal.active().asReversed().forEach(::add)
    }.build())

    @Test fun mixedReceiptKeepsOneDebitAndSeparateSharesAcrossOffsets() {
        val account = post(OpenAccount("Wallet", 10000))
        val loan = post(Loan("Jo", 700, Direction.IOwe))
        val lent = PersonAmount("Jo", 1500)
        val receipt = post(Purchase(10000, mapOf(account to 6000L),
            borrowed = listOf(PersonAmount("Kai", 1000)),
            contributions = listOf(PersonAmount(" SAM ", 3000)),
            advanced = listOf(lent), treated = listOf(PersonAmount("Sam", 2500))))
        val effect = journal.find(receipt)!!.effect
        assertEquals(6000L, effect.outflow)
        assertEquals(5500L, effect.spending)
        assertEquals(1500L, report().outstanding)
        post(offsetPayment(mapOf(loan to 700L), mapOf(lent.id to 700L)))
        post(Repay(lent.id, 300, account = account))
        val totals = report()
        assertEquals(500L, totals.outstanding)
        assertEquals(1500L, totals[ShareKind.Lent])
        assertEquals(2500L, totals[ShareKind.Treat])
        assertEquals(3000L, totals[ShareKind.Contribution])
        assertEquals(2, totals.events.distinctBy { it.person }.size)
        assertEquals(1, totals.receipts)
    }

    @Test fun cannotTreatSomeoneWithAnotherPersonsContribution() {
        val account = post(OpenAccount("Wallet", 1000))
        val part = PersonAmount("Jo", 501)
        val buy = Purchase(1000, mapOf(account to 500L),
            contributions = listOf(PersonAmount("Lee", 500)), treated = listOf(part))
        assertThrows(IllegalArgumentException::class.java) { post(buy) }
        post(buy.copy(treated = listOf(part.copy(cents = 500))))
        assertTrue(journal.cursor.position.debts.isEmpty())
        assertEquals(500L, journal.cursor.position.holdings)
    }

    @Test fun oldEncodingIsUnchangedAndNewSharesSurviveReplay() {
        val codec = Json { encodeDefaults = true }
        val original = codec.encodeToString(Purchase(100))
        assertFalse(original.contains("treated"))
        assertTrue(codec.decodeFromString<Purchase>(original).treated.isEmpty())
        val account = post(OpenAccount("Wallet", 1000))
        post(Purchase(1000, mapOf(account to 1000L), treated = listOf(PersonAmount("Jo", 1000))))
        val replay = Journal("people")
        codec.decodeFromString<List<Record>>(codec.encodeToString(journal.history())).forEach {
            replay.post(it.command, Instant.ofEpochMilli(it.committedAt))
        }
        assertEquals(journal.active(), replay.active())
    }
}
