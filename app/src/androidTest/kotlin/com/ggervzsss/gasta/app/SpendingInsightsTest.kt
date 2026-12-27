package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.analytics.ReportScreen
import com.ggervzsss.gasta.app.settings.*
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SpendingInsightsTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private val ride = "Tricycle – Southville to Piggery"
    private val bank = Entry(OpenAccount("Transport wallet", 5000000), clock.millis() - 60 * 86400000L, "UTC")
    private fun past(): List<Entry> = buildList {
        add(bank)
        for (ago in 28 downTo 1) {
            val amount = if (ago <= 7) 3000L else 2000L
            add(Entry(Purchase(amount, mapOf(bank.id to amount), category = "transport"),
                clock.millis() - ago * 86400000L + 3600000L, "UTC", note = ride))
        }
    }

    @Test fun explainEstimatesAndFollowWeeklyComparisonToContributingReceipts() {
        show(Purchase(1000), dark = theme == "dark", earlier = past()) { h, _ ->
            Surface { ReportScreen(h, model, {}) {} }
        }
        node(hasText("Spending estimates")).performScrollTo().assertIsDisplayed()
        node(hasText("₱30.00")).assertExists()
        node(hasText("₱630.00")).assertExists()
        node(hasText("₱70.00 more", substring = true)).performScrollTo().assertIsDisplayed()
        node(hasText(ride)).performScrollTo().assertIsDisplayed()
        captureFixtureWindow("outlook-$theme")
        tap("How it works")
        node(hasText("Estimated for the rest of today")).assertIsDisplayed()
        captureFixtureWindow("outlook-detail-$theme")
        tap("Done")
        tap("Dec 25–31, 2026")
        node(hasText("Personal spending")).assertExists()
        node(hasText("My share of purchases")).assertExists()
        node(hasContentDescription("Back")).performClick()
        node(hasText("Spending estimates")).assertExists()
        node(hasText("Year") and hasClickAction()).performClick()
        node(hasContentDescription("Monthly net spending")).assertExists()
        ui.onNodeWithText("Spending estimates").assertDoesNotExist()
        assertEquals(1L, runBlocking { store.home() }.cursor.revision)
    }

    @Test fun independentPreferencesHideForecastsAndNotesAtLargeTypeSize() {
        var settings by mutableStateOf(Appearance(textSize = TextSize.Largest, expenseSuggestions = false))
        show(dark = theme == "dark", earlier = past()) { h, _ ->
            ApplyPreferences(settings) { Surface { ReportScreen(h, model, {}) {} } }
        }
        node(hasText("Spending estimates")).performScrollTo().assertIsDisplayed()
        tap("How it works")
        node(hasText("Friday")).performScrollTo().assertIsDisplayed()
        captureFixtureWindow("outlook-large-$theme")
        tap("Done")
        ui.onNodeWithText(ride).assertDoesNotExist()
        ui.runOnIdle { settings = settings.copy(spendingEstimates = false) }
        node(hasText("Spending patterns")).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Spending estimates").assertDoesNotExist()
        ui.runOnIdle { settings = settings.copy(spendingPatterns = false) }
        ui.onNodeWithText("Spending patterns").assertDoesNotExist()
    }

    @Test fun weeklyEstimateAndCategoryReviewUseTheRightWindows() {
        show(Purchase(10000, category = "transport"), dark = theme == "dark", earlier = past()) { h, _ ->
            Surface { ReportScreen(h, model, {}) {} }
        }
        node(hasContentDescription("Choose period")).performClick()
        tap("Week")
        tap("This week")
        node(hasText("By week end")).performScrollTo().assertIsDisplayed()
        // Five ₱30 fares and today's ₱100, plus ₱20 this evening and ₱20 on Saturday.
        node(hasText("₱290.00")).assertExists()
        node(hasText("Spending") and hasClickAction()).performClick()
        node(hasText("Largest category change")).performScrollTo().assertIsDisplayed()
        node(hasText("₱120.00 more for Transportation", substring = true)).assertExists()
        node(hasText("Review Transportation")).performScrollTo().assertIsDisplayed()
        captureFixtureWindow("category-change-$theme")
        tap("Review Transportation")
        node(hasText("My share of purchases")).assertIsDisplayed()
        node(hasText("₱250.00")).assertIsDisplayed()
        node(hasContentDescription("Back")).performClick()
        node(hasText("Spending")).assertIsSelected()
    }

    @Test fun includeAllEightWeeksEvenWhenReceiptsSpanMultiplePages() {
        val history = buildList {
            add(bank)
            for (ago in 56 downTo 1) repeat(10) { index ->
                val time = clock.millis() - ago * 86400000L + (index + 1) * 1000L
                add(Entry(Purchase(200, mapOf(bank.id to 200L)), time, "UTC"))
            }
        }
        show(dark = theme == "dark", earlier = history) { h, _ ->
            Surface { ReportScreen(h, model, {}) {} }
        }
        node(hasText("8 tracked Fridays", substring = true)).performScrollTo().assertIsDisplayed()
        node(hasText("₱620.00")).assertExists()
        runBlocking {
            val head = store.home().cursor
            val result = requireNotNull(store.spendingOutlook(clock.instant(), head))
            assertEquals(8, result.matchingDays)
            assertEquals(2000L, result.remainingToday)
            assertEquals(7, result.typical.size)
            assertTrue(result.typical.values.all { it == 2000L })
            assertEquals(head, store.home().cursor)
        }
    }

    @Test fun noEstimatesForSparseRecordsAndRejectStaleCursors() {
        show(dark = theme == "dark") { h, _ -> Surface { ReportScreen(h, model, {}) {} } }
        node(hasText("No personal spending in this period."))
        runBlocking {
            val home = store.home()
            assertNull(store.spendingOutlook(clock.instant(), home.cursor)?.remainingToday)
            assertNull(store.spendingOutlook(clock.instant(), home.cursor.copy(generation = "other")))
            store.save(home.command(add = listOf(entry(Purchase(1000)))))
            assertNull(store.spendingOutlook(clock.instant(), home.cursor))
        }
        node(hasText("General"))
        ui.onNodeWithText("Spending estimates").assertDoesNotExist()
    }
}
