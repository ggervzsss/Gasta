package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.presets.CategoryPicker
import com.ggervzsss.gasta.app.presets.PresetsScreen
import com.ggervzsss.gasta.app.presets.QuickPanel
import com.ggervzsss.gasta.app.presets.recordQuickExpense
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CategoryArchiveTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private val catalog = Catalog(
        presets = listOf(Preset("tea", "Iced tea", 500, "food"), Preset("bus", "Bus", 1000, "transport")),
        pins = listOf("tea", "bus") + List(10) { null },
    )
    private val archived = catalog.setArchived("food", true)

    @Test fun archiveAndRestorePreserveReceiptsPinsAndSpending() {
        show(ChangeCatalog(catalog), Purchase(500, category = "food", preset = "tea"),
            dark = theme == "dark") { h, busy ->
            PresetsScreen(h.position, { next, done ->
                model.submit(h.command(add = listOf(entry(ChangeCatalog(next)))), done)
            }, {}, busy, model, h, categories = true, history = {})
        }
        val before = runBlocking { store.home().position }
        tap("Food")
        node(hasContentDescription("Category options")).performClick()
        tap("Archive category", fixed = true)
        node(hasText("1 linked preset", substring = true))
        tap("Cancel", fixed = true)
        assertEquals(before, runBlocking { store.home().position })
        node(hasContentDescription("Category options")).performClick()
        tap("Archive category", fixed = true)
        val after = save("Archive", fixed = true)
        assertEquals(before.copy(catalog = archived), after)
        node(hasText("Archived (1)"))
        ui.onNodeWithText("Food").assertDoesNotExist()
        tap("Archived (1)", fixed = true)
        node(hasText("Food")).assertIsDisplayed()
        captureFixtureWindow("archive-$theme")
        val report = runBlocking { store.report(day) }
        assertEquals(500L, report.spending)
        assertEquals(500L, report.categories.getValue(SpendingCategory.Custom("food")))
        val blocked = runCatching { runBlocking { store.reviewCategory(store.home(), "transport", "food", day) } }
        assertTrue(blocked.exceptionOrNull() is IllegalArgumentException)
        tap("Food")
        node(hasText("Restore") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        ui.waitUntil(30000) { !model.busy.value && model.home.value?.position == before }
        assertEquals(before, runBlocking { store.home().position })
        tap("Active", fixed = true)
        node(hasText("Food")).assertIsDisplayed()
    }

    @Test fun categoryActionsRequireCleanEditsAndCanBeCancelled() {
        show(ChangeCatalog(catalog), dark = theme == "dark") { h, busy ->
            PresetsScreen(h.position, { _, _ -> fail("Unexpected save") }, {}, busy, model, h,
                categories = true, history = {})
        }
        val before = runBlocking { store.home().cursor }
        tap("Food")
        field("Category name", "Lunch")
        node(hasContentDescription("Category options")).assertIsNotEnabled()
        field("Category name", "Food")
        node(hasContentDescription("Category options")).assertIsEnabled().performClick()
        tap("Delete category", fixed = true)
        node(hasText("Delete Food?"))
        tap("Cancel", fixed = true)
        node(hasContentDescription("Category options")).performClick()
        tap("Reclassify previous expenses", fixed = true)
        node(hasText("Reclassify expenses"))
        ui.onAllNodesWithContentDescription("Close").onLast().performClick()
        node(hasContentDescription("Category options")).assertIsEnabled()
        assertEquals(before, runBlocking { store.home().cursor })
    }

    @Test fun duplicateNameDirectsTheUserToRestore() {
        show(ChangeCatalog(archived), dark = theme == "dark") { h, busy ->
            PresetsScreen(h.position, { _, _ -> fail("Unexpected save") }, {}, busy, model, h,
                categories = true, history = {})
        }
        node(hasContentDescription("New category")).performClick()
        field("Category name", " FOOD ")
        node(hasText("Restore this category from Archived."))
        node(hasText("Save category")).assertIsNotEnabled()
    }

    @Test fun reassigningAPausedPresetKeepsThePinWithoutRestoringItsFormerCategory() {
        show(ChangeCatalog(archived), dark = theme == "dark") { h, busy ->
            PresetsScreen(h.position, { next, done ->
                model.submit(h.command(add = listOf(entry(ChangeCatalog(next)))), done)
            }, {}, busy, model, h, initialPreset = "tea", history = {})
        }
        node(hasText("Paused.", substring = true))
        tap("Food")
        tap("Coffee & Drinks")
        val changed = save("Save preset").catalog
        assertTrue(changed.isArchived("food"))
        assertEquals("coffee", changed.presets.first().category)
        assertEquals(catalog.pins, changed.pins)
    }

    @Test fun recentAndSearchChoicesSkipArchivedCategories() {
        show(ChangeCatalog(archived), dark = theme == "dark") { h, _ ->
            CategoryPicker(h.position.catalog, listOf("food", "transport"), null, {}, {})
        }
        node(hasText("Recently used"))
        ui.onNodeWithText("Food").assertDoesNotExist()
        node(hasSetTextAction()).performTextReplacement("Food")
        node(hasText("No categories found"))
    }

    @Test fun historyCanStillSelectAnArchivedCategory() {
        var selected: String? = null
        show(ChangeCatalog(archived), dark = theme == "dark") { h, _ ->
            CategoryPicker(h.position.catalog, emptyList(), null, { selected = it }, {}, includeArchived = true)
        }
        node(hasSetTextAction()).performTextReplacement("Foo")
        node(hasText("Archived"))
        tap("Food")
        assertEquals("food", selected)
    }

    @Test fun pausedPinStaysOutOfQuickAddAndSearch() {
        show(ChangeCatalog(archived), dark = theme == "dark") { h, busy ->
            Surface { QuickPanel(h.position, {}, {}, {}, {}, busy) }
        }
        node(hasText("Bus"))
        ui.onNodeWithText("Iced tea").assertDoesNotExist()
        node(hasSetTextAction()).performTextReplacement("tea")
        node(hasText("No matching presets or purposes."))
    }

    @Test fun moneyAlreadySetAsideCanStillBeSpent() {
        show(ChangeCatalog(catalog), Hold("Tea", 500, "tea"), ChangeCatalog(archived),
            dark = theme == "dark") { h, busy ->
            Surface {
                QuickPanel(h.position, { buy ->
                    model.recordQuickExpense(h, buy, newId(), {}) {}
                }, {}, {}, {}, busy)
            }
        }
        node(hasText("Iced tea")).assertIsDisplayed()
        val after = save("Iced tea")
        assertEquals(0L, after.reserved)
        assertEquals(49500L, after.available)
        assertEquals(archived, after.catalog)
        node(hasText("Bus"))
        ui.onNodeWithText("Iced tea").assertDoesNotExist()
    }
}
