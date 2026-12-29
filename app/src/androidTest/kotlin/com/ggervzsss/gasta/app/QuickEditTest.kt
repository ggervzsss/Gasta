package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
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

    @Test fun inspectWithEditFirstAndPreserveSelectedMinuteWhenPriceChanges() {
        val time = Instant.now().minusSeconds(600).truncatedTo(ChronoUnit.MINUTES)
        val ride = Preset("ride", "Ride", 1500, icon = "transport")
        val cash = Position(cashDay = budgetDay(time).toString(), cash = 5200,
            reserves = mapOf("fare" to Reserve("Fare", 5000, ride.id)),
            catalog = Catalog(presets = listOf(ride), pins = List(12) { if (it == 0) ride.id else null }))
        var position by mutableStateOf(cash)
        var result: QuickExpense? = null
        ui.setContent {
            GastaTheme(false, false) {
                QuickPanel(position, { result = it }, { _, _ -> }, {}, {}, false, at = time.toEpochMilli())
            }
        }
        ui.onNodeWithText("Edit first").performClick()
        ui.onNodeWithText("Ride").performClick()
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
