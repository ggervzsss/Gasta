package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.budget.ClosedDayPanel
import com.ggervzsss.gasta.app.budget.PastBudgetPanel
import com.ggervzsss.gasta.app.design.Panel
import com.ggervzsss.gasta.app.design.Primary
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ClosedDayJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private val oldDay = "2026-12-30"

    @Test fun reduceOnlyTheSavingsActuallyMovedForALatePurchase() {
        val time = clock.instant().minusSeconds(2 * 86400)
        val opening = Entry(Start(10000), time.toEpochMilli(), clock.zone.id)
        val fare = Entry(Purchase(4000), time.plusSeconds(60).toEpochMilli(), clock.zone.id, note = "Fare")
        show(Claim(oldDay, wallet.id, 10000), dark = theme == "dark", earlier = listOf(opening)) { h, _ ->
            val change = remember { requireNotNull(h.closedChange(h.command(add = listOf(fare)), null)) }
            var ready by remember { mutableStateOf<Command?>(null) }
            if (ready == null) ClosedDayPanel(model, h, change, {}) { ready = it.first }
            else Panel("Confirm allocation", {}) {
                Primary("Confirm correction") { model.submit(requireNotNull(ready)) {} }
            }
        }
        tap("I transferred less")
        field("Reduce by (₱)", "40")
        ui.onAllNodesWithText("₱60.00").assertCountEquals(2)
        captureFixtureWindow("reallocation-$theme")
        tap("Review changes")
        assertEquals(110000L, runBlocking { store.home() }.position.balance(wallet.id))
        val end = save("Confirm correction")
        assertEquals(106000L, end.balance(wallet.id))
        assertEquals(50000L, end.available)
        assertEquals(4000L, runBlocking { store.report(Period(oldDay, oldDay)) }.spending)
    }

    @Test fun requireEveryCentavoWhenABudgetWasMissed() {
        show(dark = theme == "dark") { h, _ -> PastBudgetPanel(h, model, oldDay) {} }
        field("Opening amount (₱)", "200")
        ui.onNodeWithContentDescription("Save to Wallet (₱)").assertDoesNotExist()
        tap("Review opening")
        node(hasText("Confirm opening")).assertExists()
        captureFixtureWindow("opening-$theme")
        val end = save("Confirm opening")
        assertEquals(70000L, end.available)
        assertEquals(100000L, end.balance(wallet.id))
        assertTrue(end.pending.isEmpty())
    }
}
