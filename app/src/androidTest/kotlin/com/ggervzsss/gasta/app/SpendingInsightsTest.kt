package com.ggervzsss.gasta.app

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.analytics.ReportScreen
import com.ggervzsss.gasta.app.reminders.AlertRoute
import com.ggervzsss.gasta.app.reminders.ReminderNavigation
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
        node(hasText("Spending insights")).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Spending estimates").assertDoesNotExist()
        ui.waitForIdle()
        captureFixtureWindow("analytics-$theme")
        tap("Spending insights")
        node(hasText("Spending estimates")).performScrollTo().assertIsDisplayed()
        node(hasText("₱30.00")).assertExists()
        node(hasText("₱200.00")).assertExists()
        node(hasText("₱630.00")).assertExists()
        node(hasText("₱70.00 more", substring = true)).performScrollTo().assertIsDisplayed()
        node(hasText(ride)).performScrollTo().assertIsDisplayed()
        captureFixtureWindow("outlook-$theme")
        tap("How it works")
        node(hasText("Estimated for the rest of today")).assertIsDisplayed()
        captureFixtureWindow("outlook-detail-$theme")
        node(hasContentDescription("Close")).performClick()
        tap("Weekly spending")
        node(hasText("Dec 25–31, 2026")).assertIsDisplayed()
        tap("View receipts")
        node(hasText("Personal spending")).assertExists()
        node(hasText("My share of purchases")).assertExists()
        node(hasContentDescription("Back")).performClick()
        node(hasText("Spending estimates")).assertExists()
        node(hasContentDescription("Back")).performClick()
        node(hasContentDescription("Choose period")).performClick()
        tap("Year")
        tap("Show year")
        node(hasContentDescription("Monthly net spending")).assertExists()
        ui.onNodeWithText("Spending estimates").assertDoesNotExist()
        assertEquals(1L, runBlocking { store.home() }.cursor.revision)
    }

    @Test fun independentPreferencesHideForecastsAndNotesAtLargeTypeSize() {
        var settings by mutableStateOf(Appearance(textSize = TextSize.Largest, expenseSuggestions = false))
        show(dark = theme == "dark", earlier = past()) { h, _ ->
            ApplyPreferences(settings) { Surface { ReportScreen(h, model, {}) {} } }
        }
        tap("Spending insights")
        node(hasText("Spending estimates")).performScrollTo().assertIsDisplayed()
        tap("How it works")
        node(hasText("Friday")).performScrollTo().assertIsDisplayed()
        captureFixtureWindow("outlook-large-$theme")
        node(hasContentDescription("Close")).performClick()
        ui.onNodeWithText(ride).assertDoesNotExist()
        ui.runOnIdle { settings = settings.copy(spendingEstimates = false) }
        node(hasText("Spending patterns")).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Spending estimates").assertDoesNotExist()
        ui.runOnIdle { settings = settings.copy(spendingPatterns = false) }
        node(hasText("Spending insights are off")).assertIsDisplayed()
        ui.onNodeWithText("Spending patterns").assertDoesNotExist()
        tap("Open Personalization")
        node(hasText("Privacy")).assertExists()
        node(hasContentDescription("Back")).performClick()
        node(hasText("Spending insights are off")).assertExists()
    }

    @Test fun weeklyEstimateAndCategoryReviewUseTheRightWindows() {
        show(Purchase(10000, category = "transport"), dark = theme == "dark", earlier = past()) { h, _ ->
            Surface { ReportScreen(h, model, {}) {} }
        }
        node(hasContentDescription("Choose period")).performClick()
        tap("Week")
        tap("This week")
        tap("Spending insights")
        node(hasText("By week end")).performScrollTo().assertIsDisplayed()
        // Five ₱30 fares and today's ₱100, plus ₱20 this evening and ₱20 on Saturday.
        node(hasText("₱290.00")).assertExists()
        node(hasText("Up ₱120.00", substring = true)).performScrollTo().assertIsDisplayed()
        captureFixtureWindow("category-change-$theme")
        tap("Transportation")
        node(hasText("₱130.00")).assertIsDisplayed()
        node(hasText("Average per receipt")).performScrollTo().assertIsDisplayed()
        node(hasText("₱41.67 vs ₱21.67")).assertExists()
        captureFixtureWindow("receipt-counts-$theme")
        tap("View receipts")
        node(hasText("My share of purchases")).assertIsDisplayed()
        node(hasText("₱250.00")).assertIsDisplayed()
        node(hasContentDescription("Back")).performClick()
        node(hasText("Spending patterns")).assertExists()
        node(hasContentDescription("Back")).performClick()
        node(hasText("Summary")).assertIsSelected()
        node(hasContentDescription("Choose period") and hasText("Dec 27, 2026 – Jan 1, 2027")).assertExists()
        node(hasText("Spending") and hasClickAction()).performClick()
        node(hasText("Daily average")).assertExists()
        ui.onNodeWithText("Spending patterns").assertDoesNotExist()
        ui.onNodeWithText("Largest category change").assertDoesNotExist()
    }

    @Test fun unusualPurchaseLeadsToTheRightDay() {
        show(Purchase(35000, category = "transport"), dark = theme == "dark", earlier = past()) { h, _ ->
            Surface { ReportScreen(h, model, {}) {} }
        }
        tap("Spending insights")
        tap("Unusual purchase")
        node(hasText("Typical purchase")).performScrollTo().assertIsDisplayed()
        node(hasText("Based on the median of 22 purchases", substring = true)).assertExists()
        captureFixtureWindow("unusual-$theme")
        tap("View receipts")
        node(hasText("My share of purchases")).assertExists()
        node(hasText("₱350.00")).assertExists()
        node(hasContentDescription("Back")).performClick()
        node(hasText("Spending patterns")).assertExists()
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
        tap("Spending insights")
        node(hasText("₱620.00")).performScrollTo().assertIsDisplayed()
        tap("How it works")
        node(hasText("8 tracked Fridays", substring = true)).performScrollTo().assertIsDisplayed()
        node(hasContentDescription("Close")).performClick()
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

    @Test fun explainTheHistoricalRangeAndFullyTrackedWeeksAtLargeSize() {
        val rows = buildList {
            add(bank)
            for (ago in 56 downTo 1) {
                val amount = if (ago % 7 == 0) 1000L * (ago / 7) else 2000L
                add(Entry(Purchase(amount, mapOf(bank.id to amount)),
                    clock.millis() - ago * 86400000L + 3600000L, "UTC"))
            }
        }
        show(dark = theme == "dark", earlier = rows) { h, _ ->
            ApplyPreferences(Appearance(textSize = TextSize.Largest)) {
                Surface { ReportScreen(h, model, {}) {} }
            }
        }
        tap("Spending insights")
        tap("How it works")
        node(hasText("Past spending after this time")).performScrollTo().assertIsDisplayed()
        node(hasText("₱20.00 – ₱70.00")).performScrollTo().assertIsDisplayed()
        node(hasText("8 fully tracked weeks", substring = true)).performScrollTo().assertIsDisplayed()
        node(hasContentDescription("Close")).performClick()
        node(hasText("Spending estimates")).assertExists()
    }

    @Test fun explainLargerBudgetsAndAccountForBillsOnTheirDueDates() {
        val rows = buildList {
            for (ago in 28 downTo 1) {
                val at = clock.millis() - ago * 86400000L
                // Each historical budget closes at zero before the next one opens.
                val amount = if (ago <= 3) 6000L else 2000L
                add(Entry(Start(amount), at - 3600000L, "UTC"))
                add(Entry(Purchase(amount), at + 3600000L, "UTC"))
            }
        }
        show(ChangeBill("Power", "2027-01-01", 1000), ChangeBill("Water", "2027-01-02", 15000),
            dark = theme == "dark", earlier = rows) { h, _ ->
            ApplyPreferences(Appearance(textSize = TextSize.Largest)) {
                Surface { ReportScreen(h, model, {}) {} }
            }
        }
        tap("Spending insights")
        // The week already includes two ₱20 days and three ₱60 days.
        node(hasText(money(22000L + 4000 + 15000))).performScrollTo().assertIsDisplayed()
        tap("How it works")
        node(hasText("Increase for a larger budget")).performScrollTo().assertIsDisplayed()
        node(hasText("Unpaid bills due today")).performScrollTo().assertIsDisplayed()
        node(hasContentDescription("Close")).performClick()
        runBlocking {
            val home = store.home()
            val before = requireNotNull(store.spendingOutlook(clock.instant(), home.cursor))
            assertEquals(4000L, before.remainingToday)
            val cycle = home.position.bills.values.first { it.name == "Power" }.cycle
            store.save(home.command(add = listOf(entry(Purchase(1000, billCycle = cycle)))))
            val after = requireNotNull(store.spendingOutlook(clock.instant(), store.home().cursor))
            assertEquals(1000L, after.todaySpent)
            assertFalse(after.billsDue.containsKey(after.today))
        }
    }

    @Test fun noEstimatesForSparseRecordsAndRejectStaleCursors() {
        show(dark = theme == "dark") { h, _ -> Surface { ReportScreen(h, model, {}) {} } }
        node(hasText("No personal spending in this period."))
        tap("Spending insights")
        node(hasText("at least three tracked", substring = true)).assertExists()
        ui.onNodeWithText("By the end of today").assertDoesNotExist()
        node(hasContentDescription("Back")).performClick()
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

    @Test fun gearReturnsToInsightsAndSavingAPresetPreservesSpending() {
        show(dark = theme == "dark", earlier = past()) { h, _ ->
            Surface { ReportScreen(h, model, {}) {} }
        }
        val before = runBlocking { store.home() }
        tap("Spending insights")
        node(hasContentDescription("Personalization")).performClick()
        node(hasText("Expense suggestions")).assertExists()
        node(hasContentDescription("Back")).performClick()
        tap("Create Quick Add preset")
        // Only the seven ₱30 fares are recent enough for the recurring purchase shortcut.
        node(hasText("Position 1")).assertExists()
        ui.onAllNodesWithText("₱30.00").onLast().assertIsDisplayed()
        captureFixtureWindow("preset-review-$theme")
        node(hasContentDescription("Close")).performClick()
        assertEquals(before.cursor, runBlocking { store.home() }.cursor)
        tap("Create Quick Add preset")
        field("Preset name", "Tricycle fare")
        awaitKeyboardResize()
        val after = save("Save preset")
        assertEquals(before.position.available, after.available)
        assertEquals(before.position.balance(bank.id), after.balance(bank.id))
        val preset = after.catalog.presets.single()
        assertEquals(Preset(preset.id, "Tricycle fare", 3000, "transport", ride, "transport"), preset)
        assertEquals(preset.id, after.catalog.pins.first())
        node(hasText("How it works")).assertExists()
        ui.onNodeWithText("Create Quick Add preset").assertDoesNotExist()
    }

    @Test fun spendingNotificationAndWidgetOpenDifferentDestinations() {
        show(dark = theme == "dark", earlier = past()) { h, _ ->
            val pending by model.notificationTarget.collectAsState()
            var route by remember { mutableStateOf<androidx.navigation3.runtime.NavKey?>(null) }
            ReminderNavigation(model, h, pending, remember { SnackbarHostState() }, true, false,
                { route = it }, {}, {})
            Surface {
                if (route != null) ReportScreen(h, model, { route = null }, fromReminder = route == InsightReminder) {}
            }
        }
        ui.runOnIdle { model.notifyRoute(AlertRoute("Reports", "insight")) }
        node(hasText("Spending estimates")).assertExists()
        node(hasContentDescription("Back")).performClick()
        ui.onNodeWithText("Spending insights").assertDoesNotExist()
        ui.runOnIdle { model.notifyRoute(AlertRoute("Reports", widget = true)) }
        node(hasText("Summary")).assertIsSelected()
    }

    @Test fun largeEstimatesAndLongRoutesRemainReadable() {
        val amount = 123456789012L
        val label = "Evening ride from the university via Southville to the terminal and back"
        val opening = Entry(OpenAccount("Travel wallet", amount * 100), bank.at, "UTC")
        val rows = (28 downTo 1).map { ago ->
            Entry(Purchase(amount, mapOf(opening.id to amount), category = "transport"),
                clock.millis() - ago * 86400000L + 3600000L, "UTC", note = label)
        }
        show(dark = theme == "dark", earlier = listOf(opening) + rows) { h, _ ->
            ApplyPreferences(Appearance(textSize = TextSize.Largest)) {
                Surface { ReportScreen(h, model, {}) {} }
            }
        }
        tap("Spending insights")
        node(hasText(money(amount))).performScrollTo().assertIsDisplayed()
        node(hasText(money(amount * 7))).assertExists()
        node(hasText(money(amount * 31))).performScrollTo().assertIsDisplayed()
        captureFixtureWindow("large-estimates-$theme")
        node(hasText(label)).performScrollTo().assertIsDisplayed()
        tap("Create Quick Add preset")
        node(hasText("Position 1")).performScrollTo().assertIsDisplayed()
        node(hasContentDescription("Close")).performClick()
        assertEquals(1L, runBlocking { store.home() }.cursor.revision)
    }
}
