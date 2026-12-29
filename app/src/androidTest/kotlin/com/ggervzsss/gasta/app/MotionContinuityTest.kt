package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.entry.Plan
import com.ggervzsss.gasta.app.entry.PlanPanel
import com.ggervzsss.gasta.app.payments.BillsScreen
import org.junit.Assert.*
import org.junit.Test

class MotionContinuityTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private val handle get() = node(hasContentDescription("Close"))

    @Test fun editingASourceKeepsTheSameSheetAndDismissesOnce() {
        var exits = 0
        show(dark = theme == "dark") { home, _ ->
            var open by remember { mutableStateOf(true) }
            if (open) PlanPanel(home.position, 5000, Plan(), { exits++; open = false }) {}
            else Text("Returned")
        }
        val id = handle.fetchSemanticsNode().id
        tap("Split")
        tap("+ Add source")
        tap("Account")
        tap("Wallet")
        field("Amount (₱)", "10")
        awaitKeyboardResize()
        handle.performSemanticsAction(SemanticsActions.Dismiss)
        tap("Keep editing", true)
        node(hasContentDescription("Amount (₱)")).assertTextEquals("10")
        handle.performClick()
        tap("Discard", true)
        node(hasText("Choose account")).assertIsDisplayed()
        handle.performClick()
        node(hasText("Add source")).assertIsDisplayed()
        handle.performClick()
        node(hasText("Payment")).assertIsDisplayed()
        assertEquals(id, handle.fetchSemanticsNode().id)
        assertEquals(0, exits)
        val top = handle.fetchSemanticsNode().boundsInRoot.top
        ui.mainClock.autoAdvance = false
        try {
            handle.performSemanticsAction(SemanticsActions.Dismiss)
            ui.mainClock.advanceTimeBy(80)
            assertEquals(0, exits)
            assertTrue(handle.fetchSemanticsNode().boundsInRoot.top > top)
            captureFixtureWindow("sheet-exit-$theme")
        } finally {
            ui.mainClock.autoAdvance = true
        }
        node(hasText("Returned")).assertIsDisplayed()
        assertEquals(1, exits)
    }

    @Test fun paymentOptionsKeepTheirWindowAndReturnOneStep() {
        show(dark = theme == "dark") { h, b -> Surface { BillsScreen(h, model, b, {}, {}) } }
        node(hasContentDescription("Payment options")).performClick()
        val id = handle.fetchSemanticsNode().id
        tap("Archived bills")
        node(hasText("No archived bills.")).assertIsDisplayed()
        handle.performTouchInput { swipe(center, center.copy(y = center.y + height * 9), 280) }
        tap("Monthly breakdown")
        node(hasText("Recurring bills")).assertIsDisplayed()
        handle.performClick()
        node(hasText("Monthly breakdown")).assertIsDisplayed()
        assertEquals(id, handle.fetchSemanticsNode().id)
    }
}
