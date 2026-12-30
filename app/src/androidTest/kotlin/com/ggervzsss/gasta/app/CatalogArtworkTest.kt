package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.design.catalogSymbols
import com.ggervzsss.gasta.app.presets.PresetsScreen
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CatalogArtworkTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private val old = Catalog(StarterCatalog.Everyday.categories,
        listOf(Preset("p", "Tric · Central to the university", 123456789, "transport", icon = "transport")),
        listOf("p") + List(11) { null })

    private fun openLibrary(categories: Boolean, preset: String? = null, slot: Int? = null) {
        show(ChangeCatalog(old), dark = theme == "dark") { home, busy ->
            PresetsScreen(home.position, { next, done ->
                model.submit(home.command(add = listOf(entry(ChangeCatalog(next)))), done)
            }, {}, {}, busy, model, home, initialPreset = preset, initialSlot = slot,
                categories = categories, history = {}, start = {})
        }
    }

    @Test fun previewAndChooseArtworkBeforeSavingAnOlderCategory() {
        openLibrary(categories = true)
        tap("Fuel")
        node(hasText("Icon · Bicycle"))
        node(hasText("Save category")).assertIsNotEnabled()
        for (symbol in catalogSymbols) {
            ui.onNode(hasContentDescription(symbol.label) and hasClickAction()).assertExists()
        }
        tap("Use Fuel pump")
        node(hasText("Icon · Fuel pump"))
        captureFixtureWindow("fuel-$theme")
        node(hasContentDescription("LPG cylinder")).performScrollTo().performClick()
        node(hasText("Icon · LPG cylinder"))
        assertEquals(old, runBlocking { store.home().position.catalog })
        val saved = save("Save category")
        assertEquals(old.copy(categories = old.categories.map {
            if (it.id == "fuel") it.copy(icon = "lpg") else it
        }), saved.catalog)
    }

    @Test fun changeOneShortcutWithoutChangingTheCategoryOrPins() {
        openLibrary(categories = false, preset = "p")
        node(hasText("Icon · Bus"))
        tap("Use Tricycle")
        node(hasText("Icon · Tricycle"))
        captureFixtureWindow("tricycle-$theme")
        assertEquals(old.copy(presets = listOf(old.presets.single().copy(icon = "tricycle"))),
            save("Save preset").catalog)
    }

    @Test fun emptyAndOccupiedPinSelections() {
        openLibrary(categories = false, slot = 1)
        node(hasContentDescription("Position 2")).assertIsSelected()
        captureFixtureWindow("empty-pin-$theme")
        ui.onNodeWithContentDescription("Position 2").performClick()
        ui.onNodeWithContentDescription("Position 1").performClick().assertIsSelected()
        captureFixtureWindow("filled-pin-$theme")
        assertEquals(old, runBlocking { store.home().position.catalog })
    }
}
