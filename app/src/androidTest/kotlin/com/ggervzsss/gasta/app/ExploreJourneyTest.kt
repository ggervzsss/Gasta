package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.ledger.*
import java.time.Instant
import java.time.ZoneId
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

/** Run in a clean disposable package. Exercise the real navigation host with the export dataset. */
class ExploreJourneyTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = requireFixtureDevice()
    }
    @get:Rule val ui = createAndroidComposeRule<MainActivity>(ComposeUiTestConfig(testTimeout = 4.minutes))
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"

    private fun find(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(25_000) { ui.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        return ui.onAllNodes(matcher).onLast()
    }
    private fun tap(text: String) = find(hasText(text) and hasClickAction()).performClick()
    private fun icon(label: String) = find(hasContentDescription(label)).performClick()
    private fun capture(name: String) {
        // Navigation3 can compose the destination while the preceding route is still visible.
        ui.mainClock.advanceTimeBy(550)
        ui.waitForIdle()
        // Capture the settled Compose tree directly. Only sheets need a multi-window image.
        when (name) {
            "yesterday", "split-leftover", "save-only", "review-leftover" -> captureFixtureWindow("$name-$theme")
            else -> ui.onRoot().captureFixture("$name-$theme")
        }
    }

    @Test fun exploreRolloverAndEveryMenuDestinationFromHome() {
        val store = (ui.activity.application as GastaApplication).ledger.get()
        find(hasText("Set budget"))
        icon("Settings")
        tap("Appearance")
        tap(if (theme == "dark") "Dark" else "Light")
        icon("Back")
        icon("Back")
        find(hasText("Set budget"))
        val now = Instant.now()
        val sample = SampleLedger(budgetDay(now), ZoneId.of("Asia/Manila"), now.toEpochMilli())
        runBlocking {
            val home = store.home()
            assertEquals(0L, home.cursor.revision)
            store.save(home.command(add = sample.history()))
        }
        find(hasText("Assign leftover"))
        capture("yesterday")
        tap("Assign leftover")
        tap("Split")
        find(hasContentDescription("Amount to save (₱)")).performTextReplacement("100")
        find(hasText("Choose an account") and hasClickAction()).performScrollTo().performClick()
        find(hasText("GoTyme") and hasClickAction()).performScrollTo().performClick()
        find(hasText("Carry into today"))
        capture("split-leftover")
        find(hasText("Save without starting today")).performScrollTo().performClick()
        find(hasText("Confirm savings"))
        capture("save-only")
        icon("Close")
        find(hasText("Continue")).performScrollTo().performClick()
        find(hasContentDescription("Add to your carry-over (₱)")).performTextReplacement("500")
        find(hasText("Review budget")).performScrollTo().performClick()
        find(hasText("Start budget"))
        capture("review-leftover")
        icon("Close")
        icon("Close")
        icon("Close")
        find(hasText("Review leftover"))
        val before = runBlocking {
            store.save(store.home().command(add = sample.currentDay()))
            store.home()
        }
        find(hasText("Available today"))
        capture("populated")
        icon("Manual Expense")
        find(hasText("Manual Entry")).assertIsSelected()
        tap("Quick Add")
        find(hasText("Pinned presets"))
        capture("presets")
        icon("Close expense entry")
        icon("Accounts")
        find(hasText("Recent activity"))
        capture("accounts")
        icon("Back")
        listOf("History" to "My spending", "Analytics" to "Categories", "Payments" to "Left to pay",
            "Loans" to "Open loans", "Groups" to "Active groups", "Money Notes" to "Pinned").forEach { (title, marker) ->
            icon("App Menu")
            tap(title)
            find(hasText(marker))
            capture(title.lowercase().replace(" ", "-"))
            icon("Back")
            find(hasContentDescription("Manual Expense"))
        }
        assertEquals(before.cursor, runBlocking { store.home().cursor })
        runBlocking {
            val extra = listOf("Snack", "Water").map {
                Entry(Hold(it, 1000), System.currentTimeMillis(), "Asia/Manila")
            }
            store.save(before.command(add = extra))
        }
        find(hasText("₱105.00 set aside"))
        icon("Manual Expense")
        find(hasText("Manual Entry"))
        tap("Quick Add")
        find(hasText("See all 5 purposes")).assertIsDisplayed()
        capture("overflow")
        tap("See all 5 purposes")
        find(hasText("Mobile load"))
        capture("all-purposes")
    }
}
