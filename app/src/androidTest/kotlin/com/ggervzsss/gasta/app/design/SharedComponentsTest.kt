package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SharedComponentsTest {
    @get:Rule val ui = createComposeRule()

    @Test fun dockInteriorShowsOnlyTheTintOverThePage() {
        var dark by mutableStateOf(false)
        ui.setContent {
            val page = if (dark) Night.surface else Day.surface
            Spacer(Modifier.testTag("dock").size(GastaSize.dockWidth, GastaSize.dockHeight)
                .background(page).dockGlass(dark))
        }
        for (night in listOf(false, true)) {
            ui.runOnIdle { dark = night }
            val page = if (night) Night.surface else Day.surface
            val expected = dockTint(night).compositeOver(page).toArgb()
            val dock = ui.onNodeWithTag("dock").captureToImage().asAndroidBitmap()
            val pixel = dock.getPixel(dock.width / 2, dock.height / 2)
            // Allow one level of rounding per channel when blending on the GPU.
            for (shift in listOf(16, 8, 0)) {
                assertEquals(((expected shr shift) and 255).toDouble(), ((pixel shr shift) and 255).toDouble(), 1.0)
            }
        }
    }

    @Test fun nightBudgetHasAnEvenFillAfterSwitchingThemes() {
        var dark by mutableStateOf(false)
        ui.setContent {
            GastaTheme(dark, systemFont = false) {
                BudgetCard(Modifier.testTag("budget")) { Spacer(Modifier.height(128.dp)) }
            }
        }
        val card = ui.onNodeWithTag("budget")
        val light = card.captureToImage().asAndroidBitmap()
        val x = light.width * 3 / 4
        check(light.getPixel(x, light.height / 4) != light.getPixel(x, light.height * 3 / 4))
        ui.runOnIdle { dark = true }
        val night = card.captureToImage().asAndroidBitmap()
        for (column in 1..3) for (row in 1..3) {
            assertEquals(NightCard.toArgb(), night.getPixel(night.width * column / 4, night.height * row / 4))
        }
    }

    @Test fun editingAndClosingTheSheetPreservesTheExactAmount() {
        var amount = "1.01"
        var saved: Long? = null
        ui.setContent {
            GastaTheme(dark = true, systemFont = false) {
                var visible by remember { mutableStateOf(true) }
                var text by remember { mutableStateOf(amount) }
                if (visible) Panel("Test payment", { visible = false }) {
                    Input("Amount (₱)", text, { text = it; amount = it }, amount = true)
                    Primary("Record", enabled = text.cents() != null) { saved = text.cents() }
                }
            }
        }
        val field = ui.onNode(hasSetTextAction() and hasContentDescription("Amount (₱)"))
        field.assertHeightIsAtLeast(55.dp).performTextReplacement("12.34")
        ui.onNodeWithText("Record").assertHeightIsAtLeast(48.dp).performClick()
        ui.onNodeWithContentDescription("Close").assertHasClickAction().performClick()
        ui.onNodeWithText("Test payment").assertDoesNotExist()
        ui.runOnIdle {
            assertEquals("12.34", amount)
            assertEquals(1234L, saved)
        }
    }
}
