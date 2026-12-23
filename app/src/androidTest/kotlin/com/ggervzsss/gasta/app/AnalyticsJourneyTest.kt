package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.activity.all
import com.ggervzsss.gasta.app.analytics.ReportScreen
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AnalyticsJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private var receipt: String? = null
    private fun display(earlier: List<Entry>, vararg actions: Action, budget: Boolean = true) {
        show(*actions, earlier = earlier, dark = theme == "dark", openBudget = budget) { h, busy ->
            var selected by remember { mutableStateOf<String?>(null) }
            Surface {
                ReportScreen(h, model, {}) { selected = it; receipt = it }
                selected?.let { ReceiptPanel(model, h, it, false, busy, { selected = null }, {}) }
            }
        }
    }
    private fun icon(label: String) = node(hasContentDescription(label)).performClick()
    private fun click(label: String) = node(hasText(label) and hasClickAction()).performClick()
    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("$label-$theme")
    }

    @Test fun tracePrincipalInterestGiftsAndLossesToSeparateReceipts() {
        val owed = entry(Loan("Ana", 10000, Direction.IOwe))
        val gift = entry(Loan("Sofia", 7000, Direction.OwedToMe))
        val loss = entry(Loan("James", 6000, Direction.OwedToMe))
        val paid = Repay(owed.id, 10000, 250, CASH)
        display(listOf(owed, gift, loss), paid, CloseDebt(gift.id, 7000, true), CloseDebt(loss.id, 6000, false),
            Purchase(2000), Move(mapOf(CASH to 500L), wallet.id))
        node(hasText("How it adds up"))
        capture("spending")
        click("Budget")
        node(hasText("Unused across days"))
        capture("budget")
        click("Cash flow")
        node(hasText("Principal paid"))
        capture("flow")
        node(hasText("Write-offs")).performScrollTo()
        capture("loans")
        tap("How it works")
        node(hasText("Got it"))
        capture("explanation")
        tap("Got it")
        val rows = runBlocking { store.all(day) }
        for ((title, action) in listOf("Principal paid" to paid, "Interest paid" to paid,
            "Gifts" to CloseDebt(gift.id, 7000, true), "Write-offs" to CloseDebt(loss.id, 6000, false))) {
            tap(title)
            val row = rows.single { it.entry.action == action }
            val name = when (title) {
                "Gifts" -> "Forgiven as a gift"
                "Write-offs" -> "Written off as a loss"
                else -> "Loan repayment"
            }
            click(name)
            node(hasContentDescription("Close"))
            assertEquals(row.entry.id, receipt)
            icon("Close")
            icon("Back")
            node(hasText("Write-offs")).assertIsDisplayed()
        }
        icon("Hide amounts")
        ui.onAllNodesWithText("₱", substring = true).assertCountEquals(0)
        tap("Principal paid")
        node(hasText("Amounts hidden"))
        icon("Close")
    }

    @Test fun refundOnlyYearAndPriorDecemberRetainTheirOwnAveragesAndEntries() {
        val last = clock.millis() - 86400000
        val start = Entry(Start(9000), last, clock.zone.id)
        val purchase = Entry(Purchase(9000), last, clock.zone.id, note = "New Year dinner")
        display(listOf(start, purchase), Refund(purchase.id, wallet.id, 3000, 3000), budget = false)
        node(hasText("No personal spending in this period."))
        capture("refund")
        tap("Daily average")
        ui.onNodeWithText("After refunds").assertDoesNotExist()
        node(hasText("No days for this average"))
        tap("Calendar days")
        node(hasText("−₱30.00 ÷ 1 day"))
        capture("average")
        tap("Done")
        icon("Choose period")
        tap("Year")
        tap("Show year")
        node(hasText("2027"))
        icon("Previous period")
        node(hasText("View exact amounts"))
        node(hasContentDescription("Monthly net spending")).assertIsDisplayed()
        ui.onRoot().captureFixture("annual-$theme")
        tap("View exact amounts")
        tap("December")
        node(hasText("Open month"))
        capture("month-breakdown")
        tap("Open month")
        node(hasText("December 2026"))
        tap("View exact amounts")
        tap("Dec 31")
        node(hasText("Open daily analytics"))
        capture("daily-breakdown")
        tap("Open daily analytics")
        node(hasText("Dec 31, 2026"))
        icon("Back")
        node(hasText("December 2026"))
        icon("Back")
        node(hasText("2026"))
        tap("View exact amounts")
        tap("December")
        tap("View entries")
        click("New Year dinner")
        node(hasContentDescription("Close"))
        assertEquals(purchase.id, receipt)
        icon("Close")
        icon("Back")
        node(hasText("2026"))
        icon("Choose period")
        tap("Month")
        tap("Dec")
        capture("period")
        tap("Show month")
        node(hasText("December 2026"))
        tap("My spending")
        node(hasText("View spending entries"))
        capture("calculation")
        icon("Close")
        icon("Choose period")
        tap("Week")
        tap("This week")
        node(hasText("View exact amounts"))
        capture("week")
        assertEquals(6000L, runBlocking { store.report(Period("2026-12-27", day.through)).net })
    }
}
