package com.ggervzsss.gasta.ledger

import java.time.Instant
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class GroupSharesTest {
    private val me = Member("Me", true)
    private val pat = Member("Pat")
    private val alex = Member("Alex")
    private val trip = Group("Weekend", listOf(me, pat, alex))
    private val journal = Journal(newId())
    private val now = Instant.parse("2027-01-15T12:00:00Z")
    private fun home() = Dashboard(journal.cursor, "2027-01-15", emptyList())
    private fun post(a: Action): String {
        val row = Entry(a, now.toEpochMilli(), "Asia/Manila")
        val cmd = home().command(add = listOf(row))
        assertTrue(journal.post(cmd, now))
        assertFalse(journal.post(cmd, now))
        return row.id
    }
    private fun undo(id: String) {
        journal.post(home().command(remove = listOf(id), reason = "Undo"), now)
    }
    private fun book() = home().position.groups.values.single()

    @Test fun mixedExactAndEqualReceiptsKeepNonParticipantsOutOfShares() {
        val id = post(trip)
        val one = GroupBuy(id, me.id, 101, trip.split(101, listOf(pat.id, me.id)))
        post(one)
        assertEquals(listOf(51L, 50L, 0L), book().share().values.toList())
        val two = GroupBuy(id, pat.id, 220, mapOf(pat.id to 20L, alex.id to 200L), exact = true)
        post(two)
        assertEquals(listOf(51L, 70L, 200L), book().share().values.toList())
        assertEquals(listOf(50L, 150L, -200L), book().balances().values.toList())
        assertThrows(IllegalArgumentException::class.java) { post(two.copy(cents = 221)) }
        assertThrows(IllegalArgumentException::class.java) { post(two.copy(exact = false)) }
        assertThrows(IllegalArgumentException::class.java) { post(two.copy(parts = mapOf("absent" to 220))) }
        assertEquals(0L, home().position.holdings)
    }

    @Test fun refundAfterSettlementReopensOnlyTheAffectedSharesWithoutCreditingCash() {
        val id = post(trip)
        val cost = post(GroupBuy(id, me.id, 10000, trip.split(10000, listOf(me.id, pat.id))))
        post(Settlement(id, pat.id, me.id, 5000))
        val returned = post(book().returnMoney(cost, me.id, 3000))
        assertEquals(listOf(Suggestion(me.id, pat.id, 1500)), book().suggestions())
        assertEquals(7000L, book().total)
        assertThrows(IllegalArgumentException::class.java) { book().returnMoney(cost, me.id, 7001) }
        assertThrows(IllegalArgumentException::class.java) { undo(cost) }
        assertEquals(0L, home().position.holdings)
        undo(returned)
        assertTrue(book().suggestions().isEmpty())
    }

    @Test fun linkPersonalRefundOnceWithoutCreatingIncomeOrDuplicatingIt() {
        post(Start(20000))
        val purchase = post(Purchase(10000))
        val personal = post(Refund(purchase, CASH, 2000, 2000))
        val id = post(trip)
        val cost = post(GroupBuy(id, me.id, 10000, trip.split(10000, listOf(me.id, alex.id))))
        val linked = post(book().returnMoney(cost, me.id, 2000, personal))
        assertThrows(IllegalArgumentException::class.java) { post(book().returnMoney(cost, me.id, 2000, personal)) }
        assertThrows(IllegalArgumentException::class.java) { undo(personal) }
        assertEquals(12000L, home().position.available)
        assertEquals(2000L, journal.active().map { it.effect.refund }.total())
        undo(linked)
        assertEquals(12000L, home().position.available)
        undo(personal)
        assertEquals(10000L, home().position.available)
    }

    @Test fun legacyRemaindersAndSerializedActionsArePreserved() {
        val codec = Json { encodeDefaults = true }
        val id = post(trip)
        val buy = GroupBuy(id, me.id, 1)
        val old = codec.encodeToString<Action>(buy)
        assertFalse(old.contains("parts"))
        assertFalse(codec.encodeToString<Action>(trip).contains("icon"))
        val ids = List(3) { post(codec.decodeFromString<Action>(old)) }
        assertEquals(listOf(1L, 1L, 1L), book().share().values.toList())
        assertEquals(1L, book().partsFor(ids[1]).getValue(pat.id))
        val revised = trip.copy(members = trip.members + Member("Jo"), originalMembers = trip.members.map { it.id })
        val row = journal.find(id)!!.entry.copy(action = revised)
        journal.post(home().command(replace = listOf(row), reason = "Add member"), now)
        assertEquals(listOf(1L, 1L, 1L, 0L), book().share().values.toList())
    }
}
