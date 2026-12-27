package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import com.ggervzsss.gasta.app.accounts.StatementScreen
import com.ggervzsss.gasta.app.budget.SetAsideScreen
import com.ggervzsss.gasta.app.guide.*
import org.junit.Test

/** These actions only appear once the user has created an account and started a budget. */
class BalanceGuideTest : LedgerScreenFixture() {
    @Test fun explainAccountActionsAndReservesWithoutActivatingThem() {
        val unexpected: () -> Unit = { error("A guide activated a financial control") }
        show { home, busy ->
            var tour by remember { mutableStateOf<Tour?>(Tour.Account) }
            val guide = remember(tour) { tour?.let(::PageGuide) }
            CompositionLocalProvider(LocalGuide provides guide) {
                if (tour == Tour.Account) {
                    StatementScreen(wallet.id, home, model, {}, unexpected, { unexpected() })
                } else {
                    SetAsideScreen(home, model, busy, {}, unexpected, { unexpected() })
                }
                guide?.Show { tour = if (tour == Tour.Account) Tour.Reserve else null }
            }
        }
        for (title in listOf("Move money", "Save room in today’s budget")) {
            node(hasText(title)).assertIsDisplayed()
            tap("Got it", fixed = true)
        }
        node(hasText("+ New")).assertIsDisplayed()
        ui.onAllNodesWithText("Got it").assertCountEquals(0)
    }
}
