package com.ggervzsss.gasta.app.design

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ggervzsss.gasta.app.Input
import com.ggervzsss.gasta.app.Panel
import com.ggervzsss.gasta.app.Primary
import com.ggervzsss.gasta.app.cents
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SharedComponentsTest {
    @get:Rule val ui = createComposeRule()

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
