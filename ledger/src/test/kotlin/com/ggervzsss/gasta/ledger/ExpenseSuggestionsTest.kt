package com.ggervzsss.gasta.ledger

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ExpenseSuggestionsTest {
    private val today = LocalDate.of(2027, 1, 4)
    private val at = today.atTime(8, 0).atZone(MANILA).toInstant()
    private val ride = "Tricycle – Southville to Piggery"
    private fun example(
        ago: Int, text: String = ride, amount: Long = 2000, hour: Int = 8, kind: String? = "transport",
        payment: String = CASH,
    ): ExpenseExample {
        val time = today.minusDays(ago.toLong()).atTime(hour, 0).atZone(MANILA).toInstant()
        val buy = Purchase(amount, mapOf(payment to amount), category = kind)
        return requireNotNull(ExpenseExample.from(Posted(Entry(buy, time.toEpochMilli(), "UTC", note = text), 1, Effect())))
    }
    private fun List<ExpenseExample>.suggest(
        amount: Long = 2000, category: String? = null, note: String = "", catalog: Catalog = Catalog(),
    ) = suggestExpense(amount, at, catalog, category, note, CASH)

    @Test fun requireRepeatedEvidenceAndRebuildFromOnlyActiveReceipts() {
        val recent = listOf(example(1), example(2, ride.lowercase()))
        assertEquals(ride, recent.suggest().bestNote)
        assertEquals("transport", recent.suggest().category?.id)
        assertEquals(ExpenseSuggestions(), recent.drop(1).suggest())
        assertEquals(ExpenseSuggestions(), listOf(example(1), example(1), example(90), example(0, hour = 9)).suggest())
        assertEquals(ExpenseSuggestions(), recent.suggest(catalog = Catalog().setArchived("transport", true)))
        assertEquals(ExpenseSuggestions(), recent.suggest(amount = 0))
    }

    @Test fun learnSimilarFaresWithMoreSupportAndRespectManualChoices() {
        val recent = (1..3).map { example(it) }
        assertNull(recent.take(2).suggest(2200).bestNote)
        assertEquals(ride, recent.suggest(2200).bestNote)
        assertNull(recent.suggest(5000).bestNote)
        assertEquals(ExpenseSuggestions(), recent.suggest(category = "food"))
        assertEquals(ExpenseSuggestions(), recent.suggest(note = "Other"))
        assertEquals("transport", recent.suggest(note = ride).category?.id)
        assertNull(recent.suggest(category = "transport").category)
        assertTrue(recent.suggest(note = ride).notes.isEmpty())
    }

    @Test fun distinguishMorningAndEveningAndOfferAlternativesForATie() {
        val mornings = (1..4).map { example(it) }
        val water = (1..4).map { example(it, "Water", kind = "food") }
        val evenings = (1..4).map { example(it, "Water", hour = 19, kind = "food") }
        val mixed = (mornings + water).suggest()
        assertNull(mixed.bestNote)
        assertNull(mixed.category)
        assertEquals(listOf(ride, "Water"), mixed.notes)
        assertEquals(ride, (mornings + evenings).suggest().bestNote)
        assertEquals("Water", (mornings + evenings).suggest(category = "food").bestNote)
        assertEquals("Water", (mornings + evenings)
            .suggestExpense(2000, at.plusSeconds(11 * 3600), Catalog(), null, "", CASH).bestNote)
    }

    @Test fun newerHabitsOutweighOldOnesAndBlankReceiptsLowerConfidence() {
        val fresh = listOf(example(1), example(2))
        val stale = (75..81).map { example(it, "Old fare") }
        assertEquals(ride, (fresh + stale).suggest().bestNote)
        assertNull((fresh + listOf(example(1, ""), example(2, ""))).suggest().bestNote)
        val huge = listOf(example(1, amount = Long.MAX_VALUE), example(2, amount = Long.MAX_VALUE))
        assertEquals(ride, huge.suggest(Long.MAX_VALUE).bestNote)
        assertNull(huge.suggest(1).bestNote)
    }

    @Test fun skipGeneratedDescriptionsAndLearnTheFullReceiptInsteadOfTheShare() {
        val buy = Purchase(2000, advanced = listOf(PersonAmount("Sam", 1000)), category = "transport")
        fun posted(day: Long, action: Action) = Posted(Entry(action, at.minusSeconds(day * 86400).toEpochMilli(),
            "UTC", note = ride), day, Effect(spending = 1000))
        val rows = listOf(posted(1, buy), posted(2, buy), posted(3, Start(2000)), posted(4, buy.copy(billCycle = "bill")),
            posted(5, buy.copy(groupShare = 1000)), posted(6, buy.copy(noteCredit = 500)))
        val examples = rows.mapNotNull(ExpenseExample::from)
        assertEquals(2, examples.size)
        assertEquals(ride, examples.suggest().bestNote)
        assertEquals(ExpenseSuggestions(), examples.suggest(1000))
    }

    @Test fun replayMorningAndEveningTripsWithoutShowingTheNextAnswer() {
        val rows = mutableListOf<ExpenseExample>()
        val home = "Tricycle – Piggery to Southville"
        var correct = 0
        var offered = 0
        for (ago in 28 downTo 1) {
            for ((hour, expected) in listOf(8 to ride, 18 to home)) {
                val time = today.minusDays(ago.toLong()).atTime(hour, 0).atZone(MANILA).toInstant()
                val result = rows.suggestExpense(2000, time, Catalog(), null, "", CASH)
                if (result.bestNote != null) offered++
                if (result.bestNote == expected) correct++
                rows.add(example(ago, expected, hour = hour))
            }
        }
        // The first two days are cold. A single most-frequent note can match only half the trips.
        assertTrue(correct > 28)
        assertEquals(correct, offered)
    }

    @Test fun offerPairsOnlyForRepeatedJointEvidenceAndEmptyFields() {
        val rides = listOf(example(1), example(2))
        assertTrue(rides.suggest().offerBoth)
        assertFalse(rides.suggest(category = "transport").offerBoth)
        assertFalse(rides.suggest(note = ride).offerBoth)
        assertFalse(rides.suggest(2200).offerBoth)
        assertTrue((rides + example(3)).suggest(2200).offerBoth)
        // Two independent two-thirds majorities share only one third of the evidence.
        val mixed = rides + listOf(example(1, kind = "food"), example(2, kind = "food"),
            example(1, "Bus"), example(2, "Bus"))
        assertEquals(ride, mixed.suggest().bestNote)
        assertEquals("transport", mixed.suggest().category?.id)
        assertFalse(mixed.suggest().offerBoth)
    }

    @Test fun separateWeekdayAndWeekendRoutinesAtTheSameTimeAndPrice() {
        val weekend = listOf(1, 2, 8, 9).map { example(it, "Bread", kind = "food") }
        val work = listOf(3, 4, 5, 6, 7).map { example(it) }
        val examples = weekend + work
        assertEquals(ride, examples.suggest().bestNote)
        val saturday = at.plusSeconds(5 * 86400)
        assertEquals("Bread", examples.suggestExpense(2000, saturday, Catalog(), null, "", CASH).bestNote)
    }

    @Test fun groupFormattingVariantsButRetainTheNewestSpellingAndRouteDirection() {
        val newest = "Tricycle — Southville to Piggery"
        val older = example(2, "TRICYCLE-  Southville to Piggery")
        val examples = listOf(older, example(1, newest))
        assertEquals(newest, examples.suggest().bestNote)
        assertEquals(listOf(newest), examples.suggest().notes)
        assertTrue(examples.suggest().offerBoth)
        assertEquals("transport", examples.suggest(note = ride).category?.id)
        assertNull(examples.suggest(note = "Tricycle – Piggery to Southville").category)
    }

    @Test fun leaveOffHourAndWeakMatchesInAlternatives() {
        val distant = (1..5).map { example(it, hour = 19) }
        val result = distant.suggest()
        assertEquals(listOf(ride), result.notes)
        assertNull(result.bestNote)
        assertFalse(result.offerBoth)
        assertEquals("transport", result.category?.id)
        assertEquals(ride, distant.suggest(category = "transport").bestNote)
        val tiedNow = listOf(example(0), example(1))
        assertEquals(ExpenseSuggestions(), tiedNow.suggest())
    }

    @Test fun keepAConsistentFareWhenTheAmountChangesAndRequireJointSupport() {
        val history = listOf(example(1, amount = 2500), example(2), example(3))
        assertEquals(ride, history.suggest(2500).bestNote)
        val mixed = listOf(example(1), example(2), example(3, "Coffee", hour = 19))
        assertEquals(ride, mixed.suggest().bestNote)
        assertFalse(mixed.suggest().offerBoth)
        assertTrue((mixed + example(4)).suggest().offerBoth)
    }

    @Test fun useThePreviousPurchaseToRankOtherwiseAmbiguousRoutes() {
        val trips = (1..8).flatMap { ago ->
            val north = ago % 2 == 0
            listOf(example(ago, if (north) "Station" else "Market", 9000, 7),
                example(ago, if (north) "North" else "South"))
        }
        val before = example(0, "Station", 9000, 7)
        val recent = trips + before
        assertEquals("North", recent.suggest().notes.first())
        assertEquals(recent.suggest(), recent.reversed().suggest())
        val other = example(0, "Market", 9000, 7)
        assertEquals("South", (trips + other).suggest().notes.first())
        // If the last two timestamps tie, neither should become a sequence signal.
        assertEquals((trips + other + before).suggest(), (trips + before + other).suggest())
    }
}
