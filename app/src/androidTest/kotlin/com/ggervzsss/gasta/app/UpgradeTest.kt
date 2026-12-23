package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Run after FirstDayTest and an in-place install. Read-only financial checks. */
@RunWith(AndroidJUnit4::class)
class UpgradeTest {
    companion object {
        @JvmStatic @BeforeClass fun requireIsolatedFixture() {
            requireFixtureDevice()
        }
    }
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun visible(label: String) {
        ui.waitUntil(60000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tap(label: String) {
        visible(label)
        ui.onNode(hasText(label) and hasClickAction()).performClick()
    }

    @Test fun originalPurchaseSurvivesUpgradeAndMatchesStatementsAndReports() {
        assertEquals(expectedTestTarget(),ui.activity.packageName)
        val store = (ui.activity.application as GastaApplication).ledger.get()
        visible("₱420.00")
        val before = runBlocking {
            val h = store.home()
            assertEquals(92000,h.position.holdings)
            val wallet = h.position.accounts.entries.single()
            assertEquals(50000,wallet.value.balance)
            val dates = Period(h.today,h.today)
            val rows = store.read(dates,100)
            val purchase = rows.single { it.entry.action is Purchase }
            assertEquals(8000,purchase.effect.spending)
            assertEquals(2,store.changes(purchase.entry.id).size)
            val report = store.report(dates)
            assertEquals(8000,report.outflow)
            assertEquals(8000,report.spending)
            assertEquals(50000,report.transfer)
            assertEquals(2,store.read(dates.copy(account=wallet.key),100).size)
            h.cursor
        }
        ui.onNodeWithContentDescription("App Menu").performClick()
        tap("Analytics")
        ui.onNodeWithContentDescription("Choose period").performClick()
        tap("Year")
        tap("Show year")
        visible("₱80.00")
        tap("Cash flow")
        visible("Internal transfers")
        ui.onNodeWithContentDescription("Back").performClick()
        visible("₱420.00")
        ui.onNodeWithContentDescription("Manual Expense").performClick()
        tap("Quick Add")
        visible("Pinned presets")
        ui.onNodeWithContentDescription("Close expense entry").performClick()
        visible("₱420.00")
        assertEquals(before,runBlocking { store.home().cursor })
    }
}
