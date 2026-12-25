package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import com.ggervzsss.gasta.app.design.BalanceField
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.entry.Plan
import com.ggervzsss.gasta.app.entry.PlanPanel
import com.ggervzsss.gasta.app.history.HistoryFilter
import com.ggervzsss.gasta.app.history.HistoryFilters
import com.ggervzsss.gasta.ledger.*
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

class AccountPickerTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = requireFixtureDevice()
    }
    @get:Rule val ui = createComposeRule()

    private val today = "2027-01-01"
    private val position = Position(cashDay = today, cash = 25000, accounts = mapOf(
        "bank" to Account("GoTyme", AccountType.Bank, 12300),
        "savings" to Account("MariBank · Savings", AccountType.Bank, 85000, issuer = "MariBank"),
        "local" to Account("Community Bank", AccountType.Bank, 0),
        "wallet" to Account("Wallet", AccountType.Cash, 50000),
        "mobile" to Account("GCash", AccountType.Wallet, 15000),
        "old" to Account("Payroll", AccountType.Bank, 3000, archived = true, issuer = "BDO"),
    ))

    private fun choice(text: String) = ui.onNode(hasText(text) and hasClickAction()).performScrollTo()

    @Test fun searchAndTapTheCardSideOfTheExpenseRow() {
        var result: Plan? = null
        ui.setContent {
            GastaTheme(false, false) {
                PlanPanel(position, 0, Plan(), {}) { result = it }
            }
        }
        choice("Account").performClick()
        ui.onNodeWithText("Payroll").assertDoesNotExist()
        val row = choice("MariBank · Savings").assertIsDisplayed()
        val name = ui.onNodeWithText("MariBank · Savings", useUnmergedTree = true)
        val inset = name.fetchSemanticsNode().boundsInRoot.left - row.fetchSemanticsNode().boundsInRoot.left
        check(inset > row.fetchSemanticsNode().boundsInRoot.height / 2)
        captureFixtureWindow("expense-accounts-light")
        ui.onNode(hasSetTextAction()).performTextReplacement("savings")
        awaitKeyboardResize()
        ui.onNodeWithText("GoTyme").assertDoesNotExist()
        choice("MariBank · Savings").performTouchInput { click(center.copy(x = inset / 2)) }
        choice("Account").assertIsSelected().assertTextContains("MariBank · Savings")
        choice("Done").performClick()
        assertEquals("savings", result?.primary)
    }

    @Test fun balanceFieldExcludesTheOtherSideAndArchivedAccountsWithLargeText() {
        var source by mutableStateOf<String?>("mobile")
        ui.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.5f)) {
                GastaTheme(true, false) {
                    BalanceField("From", position, source, { source = it }, except = "bank")
                }
            }
        }
        ui.onNodeWithText("GCash · ₱150.00").performClick()
        ui.onNodeWithText("GoTyme").assertDoesNotExist()
        ui.onNodeWithText("Payroll").assertDoesNotExist()
        choice("GCash").assertIsSelected()
        captureFixtureWindow("transfer-accounts-large-dark")
        choice("Wallet").performClick()
        ui.onNodeWithText("Wallet · ₱500.00").assertIsDisplayed()
        assertEquals("wallet", source)
    }

    @Test fun historyIncludesArchivedCardsWithoutShowingTodaysBalance() {
        val home = Dashboard(Cursor("test", position = position), today, emptyList())
        var filter: HistoryFilter? = null
        ui.setContent {
            GastaTheme(true, false) {
                HistoryFilters(home, null, HistoryFilter(), {}) { filter = it }
            }
        }
        choice("Account or budget").performClick()
        ui.onNodeWithText("₱30.00").assertDoesNotExist()
        choice("Payroll").assertTextContains("Archived")
        captureFixtureWindow("history-accounts-dark")
        choice("Payroll").performClick()
        choice("Show activity").performClick()
        assertEquals("old", filter?.account)
    }
}
