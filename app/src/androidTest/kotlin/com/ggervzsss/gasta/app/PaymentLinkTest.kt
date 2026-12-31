package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.design.Choice
import com.ggervzsss.gasta.app.design.Panel
import com.ggervzsss.gasta.app.design.Primary
import com.ggervzsss.gasta.app.receipts.MovementPicker
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PaymentLinkTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"

    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("$label-$theme")
    }

    @Test fun chooseOneOfTwoIdenticalDebitsAndDetachItWithoutRestoringDebt() {
        val debt = entry(Loan("Maya", 30000, Direction.IOwe))
        fun send(note: String) = entry(External(CASH, 5000, FlowKind.Decrease)).copy(note = note)
        val a = send("Breakfast")
        val b = send("Afternoon")
        val c = send("Earlier loan")
        val prior = entry(Repay(debt.id, 5000, link = c.id))
        show(dark = theme == "dark", openBudget = false, earlier = listOf(
            entry(Start(50000)), debt, a, b, c, prior,
        )) { home, busy ->
            var visible by remember { mutableStateOf<String?>(null) }
            var pick by remember { mutableStateOf(true) }
            var selected by remember { mutableStateOf<String?>(null) }
            var incoming by remember { mutableStateOf(true) }
            Surface {
                if (pick) Panel("Recorded payments", {}) {
                    Choice("Switch direction") { incoming = !incoming; selected = null }
                    MovementPicker(home, model, if (incoming) 5000 else -5000, selected) { selected = it }
                    Primary("Apply payment", !busy && selected != null) {
                        val payment = model.entry(Repay(debt.id, 5000, link = selected))
                        model.submit(home.command(add = listOf(payment))) { pick = false; visible = payment.id }
                    }
                } else if (visible == null) Text("Saved")
                visible?.let { id -> ReceiptPanel(model, home, id, busy, { visible = null }) }
            }
        }
        node(hasText("No matching movement", substring = true))
        tap("Switch direction")
        node(hasText("Already linked · Maya")).assertHasNoClickAction()
        node(hasText("Breakfast", substring = true)).assertHasClickAction()
        node(hasText("Apply payment")).assertIsNotEnabled()
        node(hasText("Afternoon", substring = true)).performClick()
        capture("matches")
        val linked = save("Apply payment")
        assertEquals(35000L, linked.available)
        assertEquals(20000L, linked.debts.getValue(debt.id).due)
        assertEquals(a.id, runBlocking { store.matchingMovement(-5000) }.single().entry.id)
        tap("Linked transaction")
        node(hasText("Linked activity"))
        capture("transaction")
        tap("Loan repayment")
        tap("Unlink transaction")
        node(hasText("Still outstanding · Maya"))
        capture("detach")
        val end = save("Confirm")
        assertEquals(linked.debts, end.debts)
        assertEquals(linked.cash, end.cash)
        assertEquals(setOf(a.id, b.id), runBlocking { store.matchingMovement(-5000) }.map { it.entry.id }.toSet())
        assertEquals(0L, runBlocking { store.report(day) }.spending)
    }

    @Test fun previewNewMovementReversalAndRecordOnlyGroupShares() {
        val owner = Member("Me", true)
        val pat = Member("Pat")
        val group = entry(Group("Trip", listOf(owner, pat)))
        val expense = entry(GroupBuy(group.id, owner.id, 10000))
        val payment = entry(Settlement(group.id, pat.id, owner.id, 5000, account = CASH))
        show(dark = theme == "dark", openBudget = false, earlier = listOf(
            entry(Start(50000)), group, expense, payment,
        )) { h, busy ->
            if (payment.id in h.position.groups.getValue(group.id).settlements)
                ReceiptPanel(model, h, payment.id, busy, {})
        }
        node(hasContentDescription("Transaction options")).performClick()
        tap("Undo settlement", fixed = true)
        node(hasText("₱0.00 → −₱50.00"))
        node(hasText("₱550.00 → ₱500.00"))
        capture("reverse")
        val end = save("Confirm")
        assertEquals(50000L, end.available)
        assertEquals(5000L, end.groups.getValue(group.id).suggestions().single().cents)
    }
}
