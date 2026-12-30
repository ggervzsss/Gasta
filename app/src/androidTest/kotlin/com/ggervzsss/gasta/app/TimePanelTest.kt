package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.design.TimePanel
import java.time.Instant
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class TimePanelTest {
    @get:Rule val ui = createComposeRule()

    @Test fun rejectFutureDateAndConfirmPreviousBudgetMinute() {
        val now = Instant.parse("2026-12-31T20:00:00Z")
        val original = now.minusSeconds(60)
        var saved: Long? = null
        ui.setContent {
            GastaTheme(false, false) {
                TimePanel(original.toEpochMilli(), now.toEpochMilli(), {}) { saved = it }
            }
        }
        ui.onNodeWithText("Budget day").assertDoesNotExist()
        ui.onNodeWithText("Local time", substring = true).assertDoesNotExist()
        ui.onNodeWithText("Change", substring = true).assertDoesNotExist()
        val field = ui.onNodeWithContentDescription("Date (YYYY-MM-DD)")
        val originalDate = original.atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
        field.performTextReplacement("2027-01-03")
        ui.onNodeWithText("Set time").assertIsNotEnabled()
        assertNull(saved)
        field.performTextReplacement(originalDate)
        ui.onNodeWithText("Time").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Increase minute").performClick()
        ui.onNodeWithText("Cancel").performClick()
        assertNull(saved)
        ui.onNodeWithText("Set time").performScrollTo().performClick()
        ui.waitForIdle()
        assertEquals(original.toEpochMilli(), saved)
    }
}
