package com.ggervzsss.gasta.app

import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.entry.Plan
import com.ggervzsss.gasta.app.entry.PlanPanel
import com.ggervzsss.gasta.ledger.OpenAccount
import org.junit.Assert.*
import org.junit.Test

class SheetGesturesTest : LedgerScreenFixture() {
    private val dark = InstrumentationRegistry.getArguments().getString("theme") == "dark"
    private val handle get() = ui.onNodeWithContentDescription("Close")
    private fun top() = handle.fetchSemanticsNode().boundsInRoot.top
    private var selections = 0
    private fun payment(accounts: Int = 0) {
        show(*List(accounts) { OpenAccount("Bank $it", 100000) }.toTypedArray(), dark = dark) { home, _ ->
            var open by remember { mutableStateOf(true) }
            if (open) PlanPanel(home.position, 5000, Plan(), { open = false }) {
                selections++
                open = false
            } else Text("Returned")
        }
        node(hasText("One source"))
    }

    @Test fun pullFromBodyAndHandleTracksFingerAndReturnsOnlyOneLevel() {
        payment()
        val id = handle.fetchSemanticsNode().id
        for (label in listOf("Borrowed", "Treat for me", "Account")) {
            tap(label)
            val start = top()
            handle.performTouchInput {
                down(center.copy(y = height * 2.1f))
                repeat(8) { moveBy(Offset(width * .08f, height * .22f), 20) }
            }
            assertTrue("Body of $label must follow the finger", top() > start + 30)
            handle.performTouchInput { up() }
            ui.onNodeWithText("One source").assertIsDisplayed()
            assertEquals(id, handle.fetchSemanticsNode().id)
        }
        tap("Split")
        tap("+ Add source")
        tap("Account")
        tap("Wallet")
        for (previous in listOf("Choose account", "Someone paid their part", "Apply split")) {
            handle.performTouchInput { swipe(center, center.copy(y = height * 10f), 280) }
            ui.onNodeWithText(previous).assertExists()
            assertEquals(id, handle.fetchSemanticsNode().id)
        }
        assertEquals(0, selections)
    }

    @Test fun androidBackFromSplitAmountReturnsOneLevelAtATime() {
        payment()
        tap("Split")
        tap("+ Add source")
        tap("Account")
        tap("Wallet")
        node(hasContentDescription("Amount (₱)")).assertIsDisplayed()
        val runner = InstrumentationRegistry.getInstrumentation()
        for (previous in listOf("Choose account", "Someone paid their part", "Apply split", "Returned")) {
            awaitKeyboardResize()
            ui.waitUntil(5000) { runner.uiAutomation.rootInActiveWindow?.packageName?.toString() == context.packageName }
            runner.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            node(hasText(previous)).assertIsDisplayed()
        }
        assertEquals(0, selections)
    }

    @Test fun cancelledPullRestoresTheChildEvenPastTheThreshold() {
        payment()
        tap("Account")
        val start = top()
        handle.performTouchInput {
            down(center)
            repeat(8) { moveBy(Offset(0f, height * .25f), 20) }
            cancel()
        }
        ui.onNodeWithText("Choose account").assertIsDisplayed()
        assertEquals(start, top(), 1f)
        assertEquals(0, selections)
    }

    @Test fun dirtyChildPullAsksBeforeReturningAndKeepsTheName() {
        payment()
        tap("Borrowed")
        field("Name", "A person with a long name")
        awaitKeyboardResize()
        handle.performTouchInput { swipe(center, center.copy(y = height * 3f), 250) }
        tap("Keep editing", true)
        node(hasContentDescription("Name")).assertTextEquals("A person with a long name")
        handle.performClick()
        tap("Discard", true)
        ui.onNodeWithText("One source").assertIsDisplayed()
        assertEquals(0, selections)
    }

    @Test fun smallPullSpringsBackAndLongAccountListScrollsBeforeDismissal() {
        payment(22)
        tap("Account")
        val start = top()
        handle.performTouchInput { swipe(center, center.copy(y = center.y + height * .55f), 350) }
        assertEquals(start, top(), 1f)
        val list = ui.onNode(hasScrollAction() and hasAnyDescendant(hasText("Wallet")))
        list.performTouchInput { swipeUp(durationMillis = 600) }
        list.performTouchInput { swipe(center, center.copy(y = center.y + height * .15f), 400) }
        ui.onNodeWithText("Choose account").assertIsDisplayed()
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -10000f) }
        ui.onNodeWithText("Choose account").assertIsDisplayed()
        list.performTouchInput { swipe(center, center.copy(y = center.y + height * .25f), 320) }
        ui.onNodeWithText("One source").assertIsDisplayed()
    }

    @Test fun childResizesBothWaysAndSelectionWaitsForExit() {
        payment()
        val start = top()
        val open = ui.onNodeWithText("Account")
        ui.mainClock.autoAdvance = false
        val middle = try {
            open.performClick()
            ui.mainClock.advanceTimeBy(80)
            top()
        } finally { ui.mainClock.autoAdvance = true }
        val end = top()
        assertTrue("Expected $middle between $start and $end", middle > start && middle < end)
        ui.mainClock.autoAdvance = false
        try {
            handle.performClick()
            ui.mainClock.advanceTimeBy(80)
            val returning = top()
            assertTrue(returning > start && returning < end)
        } finally { ui.mainClock.autoAdvance = true }
        assertEquals(start, top(), 1f)
        ui.mainClock.autoAdvance = false
        try {
            val daily = ui.onNodeWithText("Daily budget")
            daily.performClick()
            daily.performClick()
            ui.mainClock.advanceTimeBy(80)
            assertTrue(top() > start)
            assertEquals(0, selections)
        } finally { ui.mainClock.autoAdvance = true }
        ui.onNodeWithText("Returned").assertIsDisplayed()
        assertEquals(1, selections)
    }
}
