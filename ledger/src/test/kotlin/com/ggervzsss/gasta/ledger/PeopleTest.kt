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

    @Test fun receivedTreatNeedsNoBudgetAndDoesNotFundAnOutgoingTreat() {
        val giver = PersonAmount("Pat", 5000)
        val buy = Purchase(5000, emptyMap(), treatsReceived = listOf(giver))
        val before = journal.cursor.position
        val id = post(buy)
        assertEquals(before, journal.cursor.position)
        assertEquals(Effect(), journal.find(id)!!.effect)
        assertEquals(5000L, report()[ShareKind.TreatReceived])
        assertEquals(0L, report()[ShareKind.Treat])
        assertEquals(0L, report()[ShareKind.Contribution])
        assertFalse(buy.linkable(false))
        assertThrows(IllegalArgumentException::class.java) { post(buy.copy(cents = 4999)) }
        assertThrows(IllegalArgumentException::class.java) {
            post(buy.copy(treated = listOf(PersonAmount("Ari", 1))))
        }
        assertThrows(IllegalArgumentException::class.java) {
            post(buy.copy(cents = 10000, contributions = listOf(giver)))
        }
        assertEquals(1, journal.activeCount)
    }

    @Test fun distinctSharesForTheSamePersonKeepRefundsWithTheirPayer() {
        val account = post(OpenAccount("Wallet", 10000))
        val gift = PersonAmount("Sam", 3000)
        val buy = Purchase(10000, mapOf(account to 5000L), contributions = listOf(PersonAmount("Sam", 2000)),
            treated = listOf(PersonAmount("Sam", 1000)), treatsReceived = listOf(gift))
        val id = post(buy)
        val totals = report()
        assertEquals(1, totals.receipts)
        assertEquals(3000L, totals[ShareKind.TreatReceived])
        assertEquals(1000L, totals[ShareKind.Treat])
        assertEquals(2000L, totals[ShareKind.Contribution])
        assertEquals(5000L, journal.find(id)!!.effect.spending)
        assertEquals(5000L, journal.find(id)!!.effect.outflow)
        assertTrue(journal.cursor.position.debts.isEmpty())
        val refund = post(Refund(id, account, 1500, 0, mapOf(gift.id to 1500)))
        assertEquals(1500L, journal.cursor.position.debts.getValue("$refund/${gift.id}").due)
        val old = journal.find(id)!!.entry
        val changed = buy.copy(treatsReceived = listOf(gift.copy(person = "Lee")))
        val command = Dashboard(journal.cursor, old.day, emptyList()).command(
            replace = listOf(old.copy(action = changed)), reason = "Change giver")
        assertThrows(IllegalArgumentException::class.java) { journal.post(command, now) }
        assertEquals(old, journal.find(id)!!.entry)
    }

    @Test fun oldEncodingIsUnchangedAndNewSharesSurviveReplay() {
        val codec = Json { encodeDefaults = true }
        val original = codec.encodeToString(Purchase(100))
        assertFalse(original.contains("treated"))
        assertFalse(original.contains("treatsReceived"))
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
