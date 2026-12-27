package com.ggervzsss.gasta.app.widget

import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class WidgetRulesTest {
    @Test fun responsiveFormatsCoverEveryAdvertisedSize() {
        for (kind in Kind.entries) kind.formats.forEachIndexed { index, size ->
            assertEquals(kind.title, index, kind.format(size.first().digitToInt() * 80, size.last().digitToInt() * 76))
        }
    }

    @Test fun posesRespectTheAvailableFifthAndAnInactiveDay() {
        assertEquals(3, mood(false, 0, 0))
        assertEquals(2, mood(true, 0, 150))
        assertEquals(1, mood(true, 30, 150))
        assertEquals(0, mood(true, 31, 150))
    }

    @Test fun aRestoredLedgerCannotReuseARevealedAccountOrPreset() {
        val options = WidgetOptions(generation = "old", amounts = true, accounts = listOf("wallet"),
            presets = listOf("coffee"), source = "bank", subtitle = "Note")
        val decoded = Json.decodeFromString<WidgetOptions>(Json.encodeToString(options))
        assertEquals(options, decoded.forLedger("old"))
        val next = decoded.forLedger("new")
        assertFalse(next.amounts)
        assertNull(next.source)
        assertTrue(next.accounts.isEmpty() && next.presets.isEmpty())
        assertEquals("Hidden", next.subtitle)
    }

    @Test fun onlyAvailablePresetsAppearInTheRequestedOrder() {
        val coffee = Preset("a", "Coffee", 1250, "food")
        val tea = Preset("b", "Tea", 950)
        val catalog = Catalog(categories = listOf(Category("food", "Food", archived = true)),
            presets = listOf(coffee, tea), pins = listOf("a", "b"))
        val position = Position(catalog = catalog)
        assertEquals(listOf("preset-b" to tea), position.widgetPresets(WidgetOptions()))
        val custom = WidgetOptions(followPins = false, presets = listOf("b", "deleted", "a", "b"))
        assertEquals(listOf("preset-b" to tea), position.widgetPresets(custom))
    }

    @Test fun yearEndIncludesOutstandingAmountsButExcludesReceivables() {
        val today = LocalDate.of(2026, 12, 29)
        val loan = Debt("origin", "Shop", 3000, Direction.IOwe, 1250, Installments("2026-11-30", 3, 3000))
        val bill = Bill("bill", "Internet", "2027-01-02", 15000, false, null, "", false, 2)
        val position = Position(bills = mapOf("bill" to bill),
            debts = mapOf("shop" to loan, "friend" to loan.copy(direction = Direction.OwedToMe)))
        val options = WidgetOptions()
        assertEquals(listOf(250L, 15000L), position.upcoming(today, options).map { it.remaining })
        assertEquals("bill", position.upcoming(today, options.copy(includeLoans = false)).single().id)
        assertTrue(position.upcoming(today, options.copy(horizon = "Overdue")).isEmpty())
        assertEquals(250L, position.upcoming(today.plusDays(3), options.copy(horizon = "Overdue")).single().remaining)
    }
}
