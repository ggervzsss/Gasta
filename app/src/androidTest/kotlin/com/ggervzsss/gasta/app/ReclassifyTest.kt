package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.history.HistoryFilter
import com.ggervzsss.gasta.app.history.HistoryScreen
import com.ggervzsss.gasta.app.presets.Reclassify
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReclassifyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("$label-$theme")
    }

    @Test fun rejectStalePreviewAndShowOnlyUpdatedReceiptsWithoutChangingPresets() {
        val catalog = Catalog(presets = listOf(Preset("tea", "Iced tea", 500, "food")))
        show(ChangeCatalog(catalog), Purchase(500, category = "food", preset = "tea"),
            Purchase(1500, category = "food"), Purchase(300, category = "coffee"), dark = theme == "dark") { h, busy ->
            var filter by remember { mutableStateOf<HistoryFilter?>(null) }
            Surface {
                if (filter == null) Reclassify(model, h, catalog.category("food")!!, busy, {}, {}, { filter = it })
                else HistoryScreen(h, model, {}, {}, null, {}, filter)
            }
        }
        val before = runBlocking { store.home() }
        tap("Coffee & Drinks")
        tap("Preview changes")
        node(hasText("2 receipts · Food → Coffee & Drinks"))
        capture("review")
        node(hasText("Keep editing")).assertIsDisplayed().performClick()
        assertEquals(before.cursor, runBlocking { store.home().cursor })
        tap("Preview changes")
        node(hasText("Confirm reclassification"))
        runBlocking { store.save(before.command(add = listOf(entry(OpenSheet("Gift", amount = 1000))))) }
        ui.runOnIdle { model.resume() }
        node(hasText("Your ledger changed. Review these dates again."))
        node(hasText("Confirm reclassification")).assertIsNotEnabled()
        capture("stale")
        node(hasText("Review again")).performClick()
        tap("Preview changes")
        val rev = requireNotNull(model.home.value).cursor.revision
        node(hasText("Confirm reclassification")).performClick()
        node(hasText("View in History"))
        capture("success")
        tap("View in History")
        node(hasText("2 entries", substring = true))
        capture("history")
        val end = runBlocking { store.home() }
        assertEquals(rev + 1, end.cursor.revision)
        assertEquals(before.position.holdings, end.position.holdings)
        assertEquals(catalog, end.position.catalog)
        val report = runBlocking { store.report(day) }
        assertEquals(2300L, report.categories.getValue(SpendingCategory.Custom("coffee")))
        assertEquals(2300L, report.spending)
    }

    @Test fun emptyAndOverOneHundredNeverPostAPartialCorrection() {
        val purchases = Array<Action>(101) { Purchase(1, category = "food") }
        show(*purchases, dark = theme == "dark") { h, busy ->
            Surface { Reclassify(model, h, h.position.catalog.category("food")!!, busy, {}, {}, {}) }
        }
        val before = runBlocking { store.home() }
        tap("Preview changes")
        node(hasText("More than 100 receipts. Choose a smaller date range.")).performScrollTo()
        capture("limit")
        field("From · YYYY-MM-DD", "2026-12-01")
        field("Through · YYYY-MM-DD", "2026-12-31")
        tap("Preview changes")
        node(hasText("No matching purchases in these dates.")).performScrollTo()
        capture("empty")
        assertEquals(before.cursor, runBlocking { store.home().cursor })
    }
}
