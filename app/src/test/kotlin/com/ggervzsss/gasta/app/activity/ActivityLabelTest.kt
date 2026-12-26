package com.ggervzsss.gasta.app.activity

import com.ggervzsss.gasta.app.history.HistoryFilter
import com.ggervzsss.gasta.ledger.*
import org.junit.Assert.*
import org.junit.Test

class ActivityLabelTest {
    private val position = Position()
    private fun posted(action: Action, note: String) =
        Posted(Entry(action, 0, "Asia/Manila", note = note), 0, Effect())

    @Test fun purchasedCategorySurvivesRenamingAndReceiptKeepsTheFullNote() {
        val original = Category("food", "Meals")
        val row = posted(Purchase(500, category = "food", categorySnapshot = original), "Lunch\r\nwith friends")
        assertEquals("Meals", row.activityTitle(position, null))
        assertEquals("Meals", row.activityTitle(position, CASH))
        assertEquals("Lunch with friends", row.activityCaption(position, "Meals"))
        assertEquals("Lunch\r\nwith friends", row.title(position))
        assertTrue(HistoryFilter().matches(row, position, "friends"))
        assertTrue(HistoryFilter().matches(row, position, "Meals"))
    }

    @Test fun olderReceiptsUseTheCatalogOrGeneralAndAvoidRepeatingTheHeading() {
        val position = Position(catalog = Catalog(StarterCatalog.Original.categories))
        val fare = posted(Purchase(500, category = "transport"), " Transport ")
        assertEquals("Transport", fare.activityTitle(position, null))
        assertEquals("Daily cash", fare.activityCaption(position, "Transport"))
        val general = posted(Purchase(500), "  ")
        assertEquals("General", general.activityTitle(position, null))
        assertEquals("Daily cash", general.activityCaption(position, "General"))
    }

    @Test fun preserveSplitAndBudgetContextWhenThereIsANote() {
        val split = posted(Purchase(500, mapOf(CASH to 300L, "wallet" to 200L)), "Groceries")
        assertEquals("Groceries · Split", split.activityCaption(position, "General"))
        val budget = posted(External(CASH, 500, FlowKind.Decrease), "Adjustment")
        assertEquals("Decreased budget", budget.activityTitle(position, null))
        assertEquals("Adjustment", budget.activityCaption(position, "Decreased budget"))
    }
}
