package com.ggervzsss.gasta.app

import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.navigation3.runtime.NavKey
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.accounts.StatementScreen
import com.ggervzsss.gasta.app.payments.BillsScreen
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.app.reminders.AlertRoute
import com.ggervzsss.gasta.app.reminders.ReminderNavigation
import com.ggervzsss.gasta.ledger.*
import org.junit.Assert.*
import org.junit.Test

class SheetShortcutTest : LedgerScreenFixture() {
    private val dark = InstrumentationRegistry.getArguments().getString("theme") == "dark"
    private var parentOnly = false

    private fun open(vararg events: Entry) {
        show(earlier = events.toList(), dark = dark) { home, busy ->
            val pending by model.notificationTarget.collectAsState()
            var page by remember { mutableStateOf<NavKey?>(null) }
            var receipt by remember { mutableStateOf<String?>(null) }
            val close = { page = null }
            val details: (String) -> Unit = { receipt = it }
            ReminderNavigation(model, home, pending, remember { SnackbarHostState() }, true, page != null,
                open = { parentOnly = false; page = it }, details = details, adjust = {},
                behindSheet = { parentOnly = true; page = it })
            Surface {
                when (val target = page) {
                    is Statement -> StatementScreen(target.id, home, model, close, {}, details,
                        initialAction = target.operation)
                    is BillReminder -> BillsScreen(home, model, busy, close, details, target.cycle)
                    Bills -> BillsScreen(home, model, busy, close, details)
                    else -> Unit
                }
                receipt?.let { ReceiptPanel(model, home, it, busy) { receipt = null } }
            }
        }
    }

    @Test fun queuedWidgetActionsReturnToTheirStatement() {
        open()
        fun send(page: String) = ui.runOnIdle { model.notifyRoute(AlertRoute(page, wallet.id, widget = true)) }
        fun icon(label: String) = node(hasContentDescription(label)).performClick()
        send("Deposit")
        node(hasText("Balance after")).assertIsDisplayed()
        assertTrue(parentOnly)
        send("Withdraw")
        ui.runOnIdle { assertEquals("Withdraw", model.notificationTarget.value?.page) }
        icon("Close")
        node(hasContentDescription("Account settings")).assertIsDisplayed()
        icon("Back")
        node(hasText("Balance after")).assertIsDisplayed()
        assertTrue(parentOnly)
        icon("Close")
        icon("Back")
        send("Statement")
        node(hasContentDescription("Account settings")).assertIsDisplayed()
        ui.onNodeWithText("Balance after").assertDoesNotExist()
        assertFalse(parentOnly)
    }

    @Test fun billAndPaidReceiptKeepPaymentsAsTheParent() {
        val bill = entry(ChangeBill("Fare", "2027-01-01", 2000))
        val unpaid = entry(ChangeBill("Lunch", "2027-01-02", 5000))
        val bank = entry(OpenAccount("Travel", 5000))
        val paid = entry(Purchase(2000, mapOf(bank.id to 2000L), billCycle = bill.id + ":2027-01-01"))
        open(bank, bill, unpaid, paid)
        for ((cycle, title) in listOf(unpaid.id + ":2027-01-02" to "Bill details",
            bill.id + ":2027-01-01" to "Expense details")) {
            ui.runOnIdle { model.notifyRoute(AlertRoute("Bills", "bill-" + cycle)) }
            node(hasText(title)).assertIsDisplayed()
            assertTrue(parentOnly)
            node(hasContentDescription("Close")).performClick()
            node(hasText("Payments")).assertIsDisplayed()
            node(hasContentDescription("Back")).performClick()
        }
    }
}
