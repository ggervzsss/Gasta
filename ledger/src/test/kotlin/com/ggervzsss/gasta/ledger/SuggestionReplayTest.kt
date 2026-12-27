package com.ggervzsss.gasta.ledger

import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

/** Offline regression sample, not a measurement of any person's habits or taps. */
class SuggestionReplayTest {
    private class Score {
        var shown = 0
        var right = 0
        fun record(offered: Boolean, correct: Boolean) {
            if (offered) {
                shown++
                if (correct) right++
            }
        }
        override fun toString() = "$right correct, ${shown - right} wrong, $shown offered"
    }

    private fun history(seed: Int): List<Posted> = buildList {
        val random = Random(seed)
        repeat(120) { index ->
            val day = LocalDate.of(2026, 1, 1).plusDays(index.toLong())
            val weekend = day.dayOfWeek.value > 5
            val fare = if (index < 60) 20 else 25
            fun addReceipt(hour: Int, pesos: Int, note: String, category: String?) {
                val time = day.atTime(hour, random.nextInt(60)).atZone(MANILA).toInstant()
                val action = Purchase(pesos * 100L, category = category)
                add(Posted(Entry(action, time.toEpochMilli(), "UTC", note = note), 1, Effect()))
            }
            if (!weekend && random.nextInt(10) > 0) addReceipt(7, fare, "Outbound", "transport")
            if (weekend) addReceipt(8, 20, "Bread", "food")
            if (random.nextBoolean()) addReceipt(9, 25, "Coffee", "coffee")
            addReceipt(12, random.nextInt(9, 13) * 10, if (weekend) "Family meal" else "Lunch", "food")
            if (random.nextBoolean()) addReceipt(14, 20, "Water", "food")
            if (random.nextBoolean()) addReceipt(15, 20, "Snack", "food")
            if (!weekend) addReceipt(18, fare, if (index < 75) "Return" else "New route", "transport")
            if (random.nextInt(4) == 0) addReceipt(19, 100, "Load", "mobile")
            if (random.nextBoolean()) addReceipt(20, random.nextInt(10, 250), "Item $index", "shopping")
            if (random.nextInt(3) == 0) addReceipt(21, 20, "", null)
        }
    }

    @Test fun replayManualEntryBeforeRevealingEachReceipt() {
        val catalog = Catalog()
        val notes = Score()
        val options = Score()
        val categories = Score()
        val both = Score()
        val combined = Score()
        var total = 0
        for (seed in 1..4) {
            val past = ArrayDeque<Posted>()
            for (row in history(seed)) {
                val at = Instant.ofEpochMilli(row.entry.at)
                val buy = row.entry.action as Purchase
                val earlier = past.filter { it.entry.at < row.entry.at }
                    .mapNotNull(ExpenseExample::from)
                val result = earlier.suggestExpense(buy.cents, at, catalog, null, "", CASH)
                val noteMatch = result.bestNote.equals(row.entry.note, ignoreCase = true)
                val categoryMatch = result.category?.id == buy.category
                notes.record(result.bestNote != null, noteMatch)
                options.record(result.notes.isNotEmpty(), result.notes.any { it.equals(row.entry.note, true) })
                categories.record(result.category != null, categoryMatch)
                both.record(result.bestNote != null && result.category != null, noteMatch && categoryMatch)
                combined.record(result.offerBoth, noteMatch && categoryMatch)
                if (past.isEmpty()) assertEquals(ExpenseSuggestions(), result)
                past.addFirst(row)
                if (past.size > 500) past.removeLast()
                total++
            }
        }
        println("$total purchases. Notes $notes. Top three $options. Categories $categories. Both $both. Combined $combined.")
        // Compare both reach and errors against 0.9.1 on this exact sample.
        assertEquals(2466, total)
        assertTrue(notes.right > 287 && notes.shown - notes.right <= 81)
        assertTrue(categories.right > 1076 && categories.shown - categories.right <= 88)
        assertTrue(options.right >= 1806)
        assertTrue(combined.shown > 0 && combined.right * 100 >= combined.shown * 95)
        assertTrue(options.right >= notes.right)
    }
}
