package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import com.ggervzsss.gasta.app.budget.AdjustPanel
import com.ggervzsss.gasta.app.budget.StartBudget
import com.ggervzsss.gasta.app.home.HomeScreen
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.ledger.*
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlinx.coroutines.runBlocking

class SurfaceJourneyTest : LedgerScreenFixture() {
    @Test fun light() = review(false)
    @Test fun dark() = review(true)

    private fun review(dark: Boolean) {
        val theme = if (dark) "dark" else "light"
        val prior = Entry(Start(50000), clock.millis() - 86400000, clock.zone.id)
        show(dark = dark, openBudget = false, earlier = listOf(prior)) { home, busy ->
            var add by remember { mutableStateOf(false) }
            var receipt by remember { mutableStateOf<String?>(null) }
            HomeScreen(home, false, {}, {}, { StartBudget(model, home, busy) },
                {}, {}, { add = true }, {}, {}, {}, { receipt = it }, {}, {}, {})
            if (add) AdjustPanel(model, home, true, busy, { add = false }, {})
            receipt?.let { ReceiptPanel(model, home, it, false, busy, { receipt = null }, {}) }
        }
        node(hasText("₱200") and hasClickAction()).performClick()
        node(hasText("₱700.00")).assertIsDisplayed()
        ui.onRoot().captureFixture("start-$theme")
        assertEquals(70000L, save("Set budget").available)
        node(hasText("Add") and hasClickAction()).performClick()
        field("Amount", "500")
        field("Reason (optional)", "Extra allowance")
        node(hasText("₱1,200.00")).performScrollTo().assertIsDisplayed()
        captureFixtureWindow("add-$theme")
        assertEquals(120000L, save("Add to budget").available)
        runBlocking {
            val purchase = entry(Purchase(12500, category = "food")).copy(note = "Chicken adobo")
            store.save(store.home().command(add = listOf(purchase)))
        }
        node(hasText("Chicken adobo") and hasClickAction()).performClick()
        node(hasText("Transaction details")).assertIsDisplayed()
        node(hasText("Paid from")).performScrollTo().assertIsDisplayed()
        captureFixtureWindow("details-$theme")
        node(hasContentDescription("Close")).performClick()
        node(hasText("₱1,075.00")).assertIsDisplayed()
        ui.onRoot().captureFixture("active-$theme")
    }
}
