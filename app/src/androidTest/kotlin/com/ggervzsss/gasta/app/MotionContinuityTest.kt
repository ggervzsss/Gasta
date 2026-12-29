package com.ggervzsss.gasta.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.entry.Plan
import com.ggervzsss.gasta.app.entry.PlanPanel
import com.ggervzsss.gasta.app.payments.BillsScreen
import com.ggervzsss.gasta.app.presets.PresetsScreen
import com.ggervzsss.gasta.ledger.*
import org.junit.Assert.*
import org.junit.Test

class MotionContinuityTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private val handle get() = node(hasContentDescription("Close"))

    @Test fun openingCorrectionReturnsToTheCancellationReview() {
        show(dark = theme == "dark") { home, busy ->
            com.ggervzsss.gasta.app.budget.CancelPanel(model, home, busy, {}, {})
        }
        node(hasText("Edit starting budget"))
        val id = handle.fetchSemanticsNode().id
        tap("Edit starting budget")
        field("New cash (₱)", "430")
        tap("Review correction")
        node(hasText("Confirm correction"))
        handle.performClick()
        node(hasContentDescription("New cash (₱)")).assertTextEquals("430")
        handle.performClick()
        tap("Discard", true)
        node(hasText("Edit starting budget"))
        assertEquals(id, handle.fetchSemanticsNode().id)
        assertEquals(50000L, requireNotNull(model.home.value).position.available)
    }

    @Test fun choosingACategoryKeepsTheNoteTransactionAndItsAmount() {
        val note = entry(OpenSheet("New bike", amount = 999999900L))
        show(earlier = listOf(note), dark = theme == "dark") { home, busy ->
            com.ggervzsss.gasta.app.notes.NoteTransaction(note.id, false, emptyList(), home, model, busy, {}, {})
        }
        val id = handle.fetchSemanticsNode().id
        field("Amount (₱)", "725000")
        tap("Category")
        tap("Coffee & Drinks")
        node(hasContentDescription("Amount (₱)")).assertTextEquals("725000")
        assertEquals(id, handle.fetchSemanticsNode().id)
        handle.performClick()
        tap("Keep editing", true)
        node(hasText("Coffee & Drinks")).assertExists()
    }

    @Test fun longStepsStartAtTheHeadingAndRestoreParentScroll() {
        show(dark = theme == "dark") { _, _ ->
            var review by remember { mutableStateOf(false) }
            val step = if (review) PanelStep("Review", { review = false }) {
                repeat(35) { Text("Line $it") }
            } else PanelStep("Details") {
                repeat(35) { Text("Receipt $it") }
                Primary("Review receipt") { review = true }
            }
            step.Show {}
        }
        val id = handle.fetchSemanticsNode().id
        val action = node(hasText("Review receipt")).performScrollTo()
        val y = action.fetchSemanticsNode().boundsInRoot.top
        action.performClick()
        node(hasText("Line 0")).assertIsDisplayed()
        handle.performClick()
        assertEquals(id, handle.fetchSemanticsNode().id)
        assertEquals(y, node(hasText("Review receipt")).fetchSemanticsNode().boundsInRoot.top, 1f)
    }

    @Test fun daySummaryKeepsTheBudgetWindow() {
        show(dark = theme == "dark") { home, busy ->
            com.ggervzsss.gasta.app.budget.BudgetPanel(model, home, busy, {}, {}, {}, {}, {})
        }
        val id = handle.fetchSemanticsNode().id
        tap("Day summary")
        node(hasText("Transaction log"))
        assertEquals(id, handle.fetchSemanticsNode().id)
        handle.performClick()
        node(hasText("Budget options"))
        assertEquals(id, handle.fetchSemanticsNode().id)
    }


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

    @Test fun changedCatalogReturnsToTheListWithoutSaving() {
        val changed = mutableStateOf(false)
        show(dark = theme == "dark") { h, busy ->
            val catalog = h.position.catalog.copy(presets = listOf(Preset("test", "Updated", 2500)))
            val position = if (changed.value) h.position.copy(catalog = catalog) else h.position
            PresetsScreen(position, { _, _ -> fail() }, {}, { fail() }, busy, model, h,
                history = {}, start = {})
        }
        node(hasContentDescription("Create preset")).performClick()
        node(hasContentDescription("Close")).assertIsDisplayed()
        ui.runOnIdle { changed.value = true }
        tap("View presets", true)
        node(hasText("Quick Add presets")).assertIsDisplayed()
        tap("Library", true)
        node(hasText("Updated")).assertIsDisplayed()
    }

    @Test fun narrowTabsRevealSelectionsAndMixedChoicesStartUnselected() {
        val active = mutableIntStateOf(0)
        val direction = mutableStateOf(LayoutDirection.Ltr)
        val labels = listOf("Summary", "Spending", "Budget", "Cash flow", "People")
        show(dark = theme == "dark") { _, _ ->
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f),
                LocalLayoutDirection provides direction.value) {
                Column(Modifier.systemBarsPadding().width(270.dp)) {
                    UnderlinedTabs(labels, active.intValue) {}
                    var choice by remember { mutableIntStateOf(-1) }
                    OptionStrip(listOf("Treat", "Lend"), choice) { choice = it }
                }
            }
        }
        for (layout in LayoutDirection.entries) {
            ui.runOnIdle { direction.value = layout }
            for (next in listOf(3, 4, 0)) {
                ui.runOnIdle { active.intValue = next }
                ui.onNodeWithText(labels[next]).assertIsSelected().assertIsDisplayed()
            }
        }
        ui.onNodeWithText("Treat").assertIsNotSelected()
        ui.onNodeWithText("Lend").assertIsNotSelected().performClick()
        ui.onNodeWithText("Lend").assertIsSelected()
        ui.onNodeWithText("Treat").performClick().assertIsSelected()
    }
}
