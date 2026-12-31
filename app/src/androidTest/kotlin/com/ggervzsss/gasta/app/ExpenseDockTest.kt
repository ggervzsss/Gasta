package com.ggervzsss.gasta.app

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.entry.DraftModel
import com.ggervzsss.gasta.app.entry.EntryOverlay
import kotlinx.coroutines.cancel
import org.junit.Assert.*
import org.junit.Test

class ExpenseDockTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private val handle get() = ui.onNodeWithContentDescription("Restore dock")
    private val close get() = ui.onNodeWithContentDescription("Close expense entry")
    private fun key() = ui.onNodeWithText("1").fetchSemanticsNode().boundsInRoot

    private fun open() {
        show(dark = theme == "dark") { home, busy ->
            val drafts = remember { DraftModel(context, store) }
            val back = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                drafts.load(home.cursor.generation)
                drafts.open(home, clock.millis())
            }
            DisposableEffect(drafts) { onDispose { drafts.viewModelScope.cancel() } }
            EntryOverlay(model, drafts, home, busy, back, { fail("Unexpected close") },
                {}, {}, {}, {}, { fail("Unexpected navigation") })
        }
        node(hasText("Manual Entry")).assertIsSelected()
    }

    private fun down(button: String = "Close expense entry") {
        ui.onNodeWithContentDescription(button).performTouchInput {
            swipe(center, center.copy(y = center.y + height * .85f), 150)
        }
    }

    @Test fun keypadSwipesMoveOnlyTheKeysAndNeverTypeOrSave() {
        open()
        tap("8", true)
        val initial = key()
        val button = ui.onNodeWithText("Save expense · ₱8.00")
        val saveTop = button.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
        val people = ui.onNodeWithText("Paid for someone").fetchSemanticsNode().boundsInRoot
        assertTrue(saveTop >= people.bottom && saveTop < initial.top)
        fun unchanged() {
            assertEquals(saveTop, button.assertIsEnabled().fetchSemanticsNode().boundsInRoot.top, 1f)
            assertEquals(initial.height, key().height, 1f)
        }
        ui.onNodeWithText("1").performTouchInput { swipeDown() }
        handle.assertIsDisplayed()
        assertTrue(key().top > initial.top)
        unchanged()
        ui.onNodeWithContentDescription("Backspace").performTouchInput { swipeUp() }
        close.assertIsDisplayed()
        assertEquals(initial.top, key().top, 1f)
        unchanged()
        down("Plus")
        handle.assertIsDisplayed()
        unchanged()
        ui.onNodeWithText("5").performTouchInput { swipeUp() }
        close.assertIsDisplayed()
        unchanged()
        ui.onNodeWithText("1").performTouchInput { click() }
        ui.onNodeWithText("Save expense · ₱81.00").assertIsEnabled()
    }

    @Test fun inspectDockWhileItsShadowIsFading() {
        open()
        ui.mainClock.autoAdvance = false
        try {
            down()
            ui.mainClock.advanceTimeBy(150)
            captureFixtureWindow("fading-dock-$theme")
            ui.mainClock.advanceTimeBy(100)
            captureFixtureWindow("lowering-dock-$theme")
        } finally {
            ui.mainClock.autoAdvance = true
        }
        handle.assertIsDisplayed()
    }

    @Test fun lowerWithoutResizingAndRestoreBySwipeOrTap() {
        open()
        val initial = key()
        down()
        handle.assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        close.assertDoesNotExist()
        assertTrue(key().top > initial.top)
        assertEquals(initial.height, key().height, 1f)
        for (digit in "125") tap(digit.toString(), true)
        val save = ui.onNodeWithText("Save expense · ₱125.00").assertIsEnabled()
        assertTrue(save.fetchSemanticsNode().boundsInRoot.bottom <= handle.fetchSemanticsNode().boundsInRoot.top + 1f)
        captureFixtureWindow("lowered-$theme")
        handle.performTouchInput { swipeUp() }
        close.assertIsDisplayed()
        assertEquals(initial.top, key().top, 1f)
        captureFixtureWindow("expanded-$theme")
        down("App Menu")
        handle.assertIsDisplayed().performTouchInput { click() }
        close.assertIsDisplayed()
        down("Accounts")
        handle.assertIsDisplayed()
        pressFixtureBack()
        tap("Keep editing", true)
        handle.assertIsDisplayed()
        save.assertIsEnabled()
    }

    @Test fun switchingPagesAlwaysRestoresDockAndKeepsAmount() {
        open()
        tap("8", true)
        ui.onNodeWithText("1").performTouchInput { swipeDown() }
        handle.assertIsDisplayed()
        ui.onNodeWithText("Category").performTouchInput {
            swipe(center, center.copy(x = center.x + width * .8f), 160)
        }
        ui.onNodeWithText("Quick Add").assertIsSelected()
        handle.assertDoesNotExist()
        close.assertIsDisplayed()
        captureFixtureWindow("quick-dock-$theme")
        down()
        handle.assertDoesNotExist()
        close.assertIsDisplayed()
        ui.onNodeWithText("Search presets and purposes").performTouchInput {
            swipe(center, center.copy(x = center.x - width), 160)
        }
        ui.onNodeWithText("Manual Entry").assertIsSelected()
        val actions = close.assertIsDisplayed().fetchSemanticsNode().config[SemanticsActions.CustomActions]
        ui.runOnIdle { assertTrue(actions.single { it.label == "Collapse dock" }.action()) }
        handle.assertIsDisplayed()
        tap("Quick Add", true)
        close.assertIsDisplayed()
        tap("Manual Entry", true)
        close.assertIsDisplayed()
        handle.assertDoesNotExist()
        ui.onNodeWithText("Save expense · ₱8.00").assertIsEnabled()
        close.performTouchInput { click() }
        node(hasText("Discard expense?")).assertIsDisplayed()
    }
}
