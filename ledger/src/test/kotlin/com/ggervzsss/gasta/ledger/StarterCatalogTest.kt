package com.ggervzsss.gasta.ledger

import java.time.Instant
import org.junit.Assert.*
import org.junit.Test

class StarterCatalogTest {
    @Test fun newLedgersHaveThirteenChoicesAndNoPersonalSetup() {
        val catalog = Cursor("new").position.catalog
        assertEquals(Catalog(), catalog)
        assertEquals(Position().catalog, catalog)
        assertEquals(Journal("new").cursor.position.catalog, catalog)
        catalog.validate()
        assertEquals(listOf(
            "Transportation", "Fuel", "Food", "Coffee & Drinks", "Date", "Mobile & Data",
            "Subscriptions", "Health", "Personal Care", "Shopping & Repairs", "Entertainment",
            "Gifts & Support", "Transaction Fees",
        ), catalog.categories.map { it.name })
        assertTrue(catalog.categories.none { it.archived })
        assertTrue(catalog.presets.isEmpty())
        assertTrue(catalog.pins.all { it == null })
        assertNull(ChangeBill("Monthly bill", "2027-01-01").category)
    }

    @Test fun onlyNewLedgersUseIllustratedDefaults() {
        val old = StarterCatalog.Everyday.categories
        val fresh = Journal("new").cursor
        assertEquals(StarterCatalog.Illustrated, fresh.starter)
        val current = fresh.position.catalog.categories
        assertEquals(old.map { it.id }, current.map { it.id })
        assertEquals(listOf("transport", "fuel", "food", "coffee", "date", "phone", "subscription",
            "health", "care", "shop_repair", "show", "gift", "fee"), current.map { it.icon })
        assertEquals(listOf("transport", "bike", "food", "coffee", "tickets", "phone", "receipt",
            "health", "water", "shopping", "music", "gift", "transfer"), old.map { it.icon })
    }

    @Test fun correctionsAndUndoKeepTheLedgerOwnStartingCategories() {
        val now = Instant.parse("2027-01-01T08:00:00Z")
        val custom = Catalog(listOf(Category("class", "School"), Category("project", "Capstone")))
        for (starter in StarterCatalog.entries) {
            val journal = Journal("test", starter)
            fun post(add: List<Entry> = emptyList(), replace: List<Entry> = emptyList(), remove: List<String> = emptyList()) {
                journal.post(Command("test", journal.cursor.revision, "2027-01-01", add, replace, remove, "Correction"), now)
                assertEquals(starter, journal.cursor.starter)
            }
            fun entry(action: Action) = Entry(action, now.toEpochMilli(), "UTC")
            val buy = entry(Purchase(100, category = "transport"))
            val edit = entry(ChangeCatalog(custom))
            post(listOf(entry(Start(500)), buy))
            post(replace = listOf(buy.copy(note = "Jeep")))
            assertEquals(starter.categories, journal.cursor.position.catalog.categories)
            post(listOf(edit))
            post(replace = listOf(buy.copy(note = "Jeep - UB to HBC")))
            assertEquals(custom, journal.cursor.position.catalog)
            post(remove = listOf(edit.id))
            assertEquals(starter.categories, journal.cursor.position.catalog.categories)
            assertEquals(400L, journal.cursor.position.available)
        }
    }
}
