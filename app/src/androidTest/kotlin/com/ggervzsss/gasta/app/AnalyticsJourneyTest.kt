package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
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
                selected?.let { ReceiptPanel(model, h, it, busy, { selected = null }) }
            }
        }
    }
    private fun icon(label: String) = node(hasContentDescription(label)).performClick()
    private fun click(label: String) = node(hasText(label) and hasClickAction()).performClick()
    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("$label-$theme")
    }

    @Test fun swipesUseTheSelectedMonthAndStopAtEachEnd() {
        display(emptyList())
        node(hasText("My spending"))
        icon("Previous period")
        node(hasText("December 2026"))
        val tabs = listOf("Summary", "Spending", "Budget", "Cash flow", "People")
        fun swipe(forward: Boolean, expected: String) {
            ui.onRoot().performTouchInput { if (forward) swipeLeft() else swipeRight() }
            node(hasText(expected) and isSelected())
            node(hasText("December 2026")).assertIsDisplayed()
        }
        swipe(false, tabs.first())
        tabs.drop(1).forEach { swipe(true, it) }
        swipe(true, tabs.last())
        tabs.reversed().drop(1).forEach { swipe(false, it) }
    }

    @Test fun summaryLinksToReceiptsAndExplainsActualCashFlow() {
        display(emptyList(), Purchase(8000, category = "food"), Move(mapOf(CASH to 500L), wallet.id),
            External(wallet.id, 60000, FlowKind.Withdrawal))
        node(hasText("Summary")).assertIsSelected()
        ui.onNodeWithText("Month").assertDoesNotExist()
        node(hasText("+₱500.00")).assertIsDisplayed()
        node(hasText("−₱680.00")).assertIsDisplayed()
        node(hasText("−₱180.00")).assertIsDisplayed()
        capture("summary")
        icon("Analytics glossary")
        node(hasText("You paid or withdrew ₱180.00 more", substring = true)).assertIsDisplayed()
        capture("glossary")
        tap("Opening balance")
        node(hasText("Money you already had", substring = true)).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("You paid or withdrew", substring = true).assertDoesNotExist()
        tap("Carry-over")
        node(hasText("Unspent budget money", substring = true)).performScrollTo().assertIsDisplayed()
        icon("Close")
        click("Money out")
        node(hasText("Money out · 2 receipts"))
        icon("Back")
        click("Money in")
        node(hasText("Money in · 1 receipt"))
        icon("Back")
        tap("Food")
        node(hasText("My share · ₱80.00"))
        icon("Back")
        click("Net cash flow")
        node(hasText("Cash flow")).assertIsSelected()
        click("Summary")
        click("My spending")
        node(hasText("Spending")).assertIsSelected()
        click("Summary")
        icon("Previous period")
        node(hasText("December 2026"))
        click("People")
        ui.onNodeWithText("Year").assertDoesNotExist()
        icon("Next period")
        node(hasText("January 2027"))
        node(hasContentDescription("Next period")).assertIsNotEnabled()
        icon("Previous period")
        click("Current")
        node(hasText("January 2027"))
        assertEquals(1L, runBlocking { store.home().cursor.revision })
    }

    @Test fun annualOverviewKeepsFiveCategoriesAndOpensTheSelectedMonth() {
        fun dated(month: Int, action: Action): Entry {
            val time = java.time.LocalDate.of(2026, month, 12).atTime(12, 0).atZone(clock.zone)
            return Entry(action, time.toInstant().toEpochMilli(), clock.zone.id)
        }
        val bank = dated(1, OpenAccount("Bank", 3000000, AccountType.Bank))
        val categories = listOf("food", "transport", "shopping", "subscriptions", "health", "coffee")
        val history = buildList {
            add(bank)
            for (m in 1..12) {
                add(dated(m, External(bank.id, 850000, FlowKind.Deposit)))
                val cents = if (m == 4) 1900000L else 500000L + m * 50000L
                add(dated(m, Purchase(cents, mapOf(bank.id to cents), category = categories[(m - 1) % 6])))
            }
        }
        display(history, budget = false)
        node(hasText("No personal spending in this period."))
        icon("Analytics glossary")
        node(hasText("No money came in", substring = true)).assertIsDisplayed()
        icon("Close")
        icon("Choose period")
        node(hasText("Show month"))
        ui.onAllNodesWithText("Year").onLast().performClick()
        tap("2026")
        tap("Show year")
        node(hasText("2026"))
        val chart = node(hasContentDescription("Monthly net spending"))
        node(hasText("+₱102,000.00")).assertIsDisplayed()
        node(hasText("−₱111,000.00")).assertIsDisplayed()
        node(hasText("−₱9,000.00")).assertIsDisplayed()
        node(hasText("Subscriptions"))
        ui.onNodeWithText("Food").assertDoesNotExist()
        capture("year-summary")
        chart.performTouchInput { click(Offset(width * 3.5f / 12f, center.y)) }
        node(hasText("April 2026"))
        node(hasText("−₱10,500.00")).assertIsDisplayed()
        icon("Back")
        node(hasText("2026"))
        tap("View all")
        node(hasText("Food  ", substring = true))
        click("Summary")
        click("Net cash flow")
        tap("Lowest month · April 2026")
        node(hasText("April 2026"))
        node(hasText("Cash flow")).assertIsSelected()
    }

    @Test fun tracePrincipalInterestGiftsAndLossesToSeparateReceipts() {
        val owed = entry(Loan("Ana", 10000, Direction.IOwe))
        val gift = entry(Loan("Sofia", 7000, Direction.OwedToMe))
        val loss = entry(Loan("James", 6000, Direction.OwedToMe))
        val paid = Repay(owed.id, 10000, 250, CASH)
        display(listOf(owed, gift, loss), paid, CloseDebt(gift.id, 7000, true), CloseDebt(loss.id, 6000, false),
            Purchase(2000), Move(mapOf(CASH to 500L), wallet.id))
        click("Spending")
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
        ui.onNodeWithText("Got it").assertDoesNotExist()
        capture("explanation")
        node(hasContentDescription("Close")).performClick()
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
        ui.onNodeWithContentDescription("Hide amounts").assertDoesNotExist()
    }

    @Test fun refundOnlyYearAndPriorDecemberRetainTheirOwnAveragesAndEntries() {
        val last = clock.millis() - 86400000
        val start = Entry(Start(9000), last, clock.zone.id)
        val purchase = Entry(Purchase(9000), last, clock.zone.id, note = "New Year dinner")
        display(listOf(start, purchase), Refund(purchase.id, wallet.id, 3000, 3000), budget = false)
        node(hasText("Net cash flow") and hasText("+₱30.00")).assertIsDisplayed()
        click("Spending")
        icon("Analytics glossary")
        node(hasText("You received ₱30.00 more", substring = true)).assertIsDisplayed()
        icon("Close")
        node(hasText("No personal spending in this period."))
        capture("refund")
        tap("Daily average")
        ui.onNodeWithText("After refunds").assertDoesNotExist()
        node(hasText("No days for this average"))
        tap("Calendar days")
        node(hasText("−₱30.00 ÷ 1 day"))
        capture("average")
        node(hasContentDescription("Close")).performClick()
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
        icon("Close")
        node(hasText("Monthly net spending"))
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
