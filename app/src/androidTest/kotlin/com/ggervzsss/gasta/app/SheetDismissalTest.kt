package com.ggervzsss.gasta.app

import android.view.KeyEvent
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.accounts.CreateAccountPanel
import com.ggervzsss.gasta.app.entry.ExpenseNote
import com.ggervzsss.gasta.app.presets.CategoryPicker
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.app.settings.*
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SheetDismissalTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private val dark = theme == "dark"
    private fun handle() = node(hasContentDescription("Close") and hasClickAction())

    private fun back() {
        awaitKeyboardResize()
        val runner = InstrumentationRegistry.getInstrumentation()
        check(runner.uiAutomation.rootInActiveWindow?.packageName?.toString() == context.packageName)
        runner.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        ui.waitForIdle()
    }

    @Test fun accountSurvivesNestedPickerBackAndCancelledSwipe() {
        show(dark = dark) { home, busy ->
            var open by remember { mutableStateOf(true) }
            if (open) CreateAccountPanel(model, home, busy, { open = false }) else Text("Returned")
        }
        tap("Cash wallet")
        field("Nickname (optional)", "Pocket money")
        field("Opening balance (optional)", "1500.00")
        awaitKeyboardResize()
        tap("Change")
        node(hasText("Banks")).assertIsDisplayed()
        back()
        ui.onNodeWithText("Discard changes?").assertDoesNotExist()
        handle().assertIsDisplayed()
        captureFixtureWindow("account-form-$theme")
        handle().performTouchInput { swipe(center, center.copy(y = center.y + height * 9), 280) }
        node(hasText("Discard changes?")).assertIsDisplayed()
        captureFixtureWindow("confirm-sheet-$theme")
        tap("Keep editing", true)
        node(hasContentDescription("Nickname (optional)")).assertTextEquals("Pocket money").assertIsDisplayed()
        back()
        // The IME can regain focus after Keep editing and consume the first Back.
        awaitKeyboardResize()
        if (ui.onAllNodesWithText("Discard changes?").fetchSemanticsNodes().isEmpty()) {
            node(hasContentDescription("Opening balance (optional)")).assertIsDisplayed()
            back()
        }
        node(hasText("Discard changes?")).assertIsDisplayed()
        tap("Keep editing", true)
        handle().performClick()
        tap("Discard", true)
        node(hasText("Returned")).assertIsDisplayed()
        assertEquals(1L, runBlocking { store.home() }.cursor.revision)
    }

    @Test fun restoredTextNeedsNoPrompt() {
        show(dark = dark) { _, _ ->
            var open by remember { mutableStateOf(true) }
            if (open) ExpenseNote("Original", emptyList(), { open = false }, { emptyList() }) {} else Text("Returned")
        }
        field("Note", "")
        node(hasContentDescription("Note")).assertTextEquals("")
        awaitKeyboardResize()
        handle().assertIsDisplayed().performClick()
        tap("Keep editing", true)
        field("Note", "Original")
        node(hasContentDescription("Note")).assertTextEquals("Original")
        awaitKeyboardResize()
        handle().assertIsDisplayed().performClick()
        node(hasText("Returned")).assertIsDisplayed()
    }

    @Test fun pickerSearchIsTransientAndHandleStaysPinned() {
        show(dark = dark) { home, _ ->
            var open by remember { mutableStateOf(true) }
            if (open) CategoryPicker(home.position.catalog, listOf("transport", "food", "shopping"), null,
                { error("Selection changed") }, { open = false }) else Text("Returned")
        }
        node(hasText("Recently used")).assertIsDisplayed()
        captureFixtureWindow("sheet-category-$theme")
        ui.onNodeWithText("Close").assertDoesNotExist()
        val top = handle().fetchSemanticsNode().boundsInRoot.top
        node(hasScrollToIndexAction()).performScrollToIndex(7)
        assertEquals(top, handle().fetchSemanticsNode().boundsInRoot.top, 1f)
        node(hasSetTextAction()).performTextInput("trans")
        handle().performClick()
        node(hasText("Returned")).assertIsDisplayed()
    }

    @Test fun expenseEditCancelledWithOutsideTapKeepsReceipt() {
        show(Purchase(2000L, category = "transport"), dark = dark) { home, busy ->
            val receipt = home.recent.first { it.entry.action is Purchase }
            ReceiptPanel(model, home, receipt.entry.id, busy, {})
        }
        node(hasContentDescription("Expense options")).performClick()
        tap("Edit expense", fixed = true)
        field("Note", "An unsaved note")
        awaitKeyboardResize()
        // The shaded area above the sheet belongs to its modal window.
        val grip = handle()
        val distance = grip.fetchSemanticsNode().boundsInRoot.top
        check(distance > 0)
        grip.performTouchInput { click(center.copy(y = -distance / 2)) }
        node(hasText("Discard changes?")).assertIsDisplayed()
        tap("Discard", true)
        node(hasText("Expense details")).assertIsDisplayed()
        node(hasContentDescription("Expense options")).performClick()
        tap("Edit expense", fixed = true)
        node(hasContentDescription("Note")).assertTextEquals("")
        handle().performClick()
        node(hasText("Expense details")).assertIsDisplayed()
        assertEquals(1L, runBlocking { store.home() }.cursor.revision)
    }

    @Test fun largeFormSavesDirectly() {
        show(dark = dark) { home, busy ->
            var open by remember { mutableStateOf(true) }
            ApplyPreferences(Appearance(textSize = TextSize.Largest)) {
                if (open) CreateAccountPanel(model, home, busy, { open = false }) else Text("Returned")
            }
        }
        node(hasText("Banks")).assertIsDisplayed()
        awaitKeyboardResize()
        captureFixtureWindow("provider-large-$theme")
        tap("Cash wallet")
        field("Nickname (optional)", "Family emergency savings account")
        field("Opening balance (optional)", "1234567.89")
        ui.waitForIdle()
        awaitKeyboardResize()
        captureFixtureWindow("sheet-large-$theme")
        val result = save("Create account")
        node(hasText("Returned")).assertIsDisplayed()
        assertEquals(123456789L, result.accounts.values.single { it.name.contains("Family") }.balance)
    }
}
