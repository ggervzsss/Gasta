package com.ggervzsss.gasta.app

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.presets.QuickExpense
import com.ggervzsss.gasta.app.presets.QuickPanel
import com.ggervzsss.gasta.ledger.*
import java.time.Instant
import java.time.temporal.ChronoUnit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class QuickEditTest {
    @get:Rule val ui = createComposeRule()

    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"

    @Test fun repeatedFastFlingsStopAtTheGridEdgesWithoutBuying() {
        val presets = (1..12).map { Preset("p$it", "Ride $it", 2000) }
        val position = Position(cashDay = "2026-12-29", cash = 50000,
            catalog = Catalog(presets = presets, pins = presets.map { it.id }))
        ui.setContent {
            GastaTheme(theme == "dark", false) {
                QuickPanel(position, { fail("Fling selected a preset") }, {}, {}, {}, false,
                    Modifier.height(310.dp))
            }
        }
        val list = ui.onNode(hasScrollToIndexAction())
        val first = ui.onNodeWithText("Available today")
        val last = ui.onNodeWithText("Ride 12")
        val start = first.fetchSemanticsNode().boundsInRoot
        repeat(3) { list.performTouchInput { swipeUp(durationMillis = 100) } }
        val end = last.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        list.performTouchInput { swipeUp(durationMillis = 100) }
        assertEquals(end, last.fetchSemanticsNode().boundsInRoot)
        repeat(3) { list.performTouchInput { swipeDown(durationMillis = 100) } }
        assertEquals(start, first.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
        ui.onNodeWithText("Review expense").assertDoesNotExist()
    }

    @Test fun browseAnUnpinnedPresetAndChangeOnlyThisExpense() {
        val ride = Preset("ride", "Ride", 2000, note = "Station")
        val position = Position(cashDay = "2026-12-29", cash = 50000,
            catalog = Catalog(presets = listOf(ride)))
        val purchases = mutableListOf<QuickExpense>()
        ui.setContent {
            GastaTheme(theme == "dark", false) {
                QuickPanel(position, { purchases.add(it) }, {}, {}, {}, false)
            }
        }
        ui.onNodeWithText("Ride").assertDoesNotExist()
        ui.onNodeWithText("Browse", substring = true).performClick()
        ui.onNodeWithText("Ride").performClick()
        ui.onNodeWithText("Review expense").assertIsDisplayed()
        ui.onNodeWithText("Edit preset").assertDoesNotExist()
        assertTrue(purchases.isEmpty())
        ui.onNodeWithContentDescription("Amount this time").performTextReplacement("25")
        awaitKeyboardResize()
        ui.onNodeWithText("Record ₱25.00").performScrollTo().performClick()
        ui.waitForIdle()
        assertEquals(2500L, purchases.single().quote.purchase.cents)
        assertEquals(ride, purchases.single().preset)
        ui.onNode(hasSetTextAction()).performTextReplacement("Station")
        ui.onNodeWithText("Ride").performClick()
        ui.waitForIdle()
        assertEquals(2000L, purchases.last().quote.purchase.cents)
        assertEquals(2, purchases.size)
    }

    @Test fun holdToReviewAndPreserveSelectedMinuteWhenPriceChanges() {
        val time = Instant.now().minusSeconds(600).truncatedTo(ChronoUnit.MINUTES)
        val ride = Preset("ride", "Ride", 1500, icon = "transport")
        val cash = Position(cashDay = budgetDay(time).toString(), cash = 5200,
            reserves = mapOf("fare" to Reserve("Fare", 5000, ride.id)),
            catalog = Catalog(presets = listOf(ride), pins = List(12) { if (it == 0) ride.id else null }))
        var position by mutableStateOf(cash)
        var result: QuickExpense? = null
        ui.setContent {
            GastaTheme(theme == "dark", false) {
                QuickPanel(position, { result = it }, {}, {}, {}, false, at = time.toEpochMilli())
            }
        }
        ui.onNodeWithText("Edit first").assertDoesNotExist()
        ui.onNodeWithText("Ride").performTouchInput { longClick() }
        ui.onNodeWithText("Edit preset").assertDoesNotExist()
        ui.onNodeWithText("3 full uses · ₱5.00 extra").assertExists()
        assertNull(result)
        ui.runOnIdle { position = cash.copy(catalog = cash.catalog.copy(presets = listOf(ride.copy(cents = 2500)))) }
        ui.onNodeWithText("The usual price changed", substring = true).assertExists()
        val field = ui.onNodeWithContentDescription("Amount this time")
        field.performTextReplacement("53")
        ui.onNodeWithText("Short by ₱1.00").assertExists()
        ui.onNodeWithText("Confirm and use free cash").assertDoesNotExist()
        field.performTextReplacement("25")
        ui.waitForIdle()
        awaitKeyboardResize()
        ui.onNodeWithText("Set time · ", substring = true).performScrollTo().performClick()
        awaitKeyboardResize()
        ui.onNodeWithText("Set time").performScrollTo().assertIsEnabled().performClick()
        ui.onNodeWithText("Set time").assertDoesNotExist()
        // Focus returns to the amount field. Wait for Android to finish resizing
        // the preset sheet before scrolling to the final action.
        awaitKeyboardResize()
        ui.onNodeWithText("Record ₱25.00").performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        val recorded = ui.runOnIdle { requireNotNull(result) }
        assertEquals(time.toEpochMilli(), recorded.at)
        assertEquals(2500L, recorded.quote.purchase.reservedCents)
        assertEquals(200L, recorded.quote.after)
    }
}
