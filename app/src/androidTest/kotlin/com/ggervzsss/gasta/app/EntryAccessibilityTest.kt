package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.entry.ManualPanel
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class EntryAccessibilityTest {
    @get:Rule val ui = createComposeRule()

    @Test fun operateTheCompactCalculatorWithKeysAndNamedActionsAtDoubleTypeSize() {
        var posted = 0
        var expression by mutableStateOf("")
        ui.setContent {
            val mode = LocalInputModeManager.current
            LaunchedEffect(mode) { mode.requestInputMode(InputMode.Keyboard) }
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                GastaTheme(true, false) {
                    Surface(Modifier.widthIn(max = 320.dp)) {
                        ManualPanel(expression, { expression = it }, "Available · ₱500.00",
                            "Groceries and household supplies", "Vegetables for the week",
                            "Joint household and groceries account", {}, {}, {}, { posted++ },
                            valid = true, busy = false)
                    }
                }
            }
        }
        fun action(name: String) = ui.onNodeWithContentDescription(name).performScrollTo()
            .assertIsDisplayed().assertHasClickAction()
            .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        val plus = action("Plus")
        plus.performSemanticsAction(SemanticsActions.RequestFocus)
        plus.assertIsFocused().performKeyInput {
            pressKey(Key.Four)
            pressKey(Key.Minus)
            pressKey(Key.One)
            pressKey(Key.Equals)
        }
        ui.runOnIdle { assertEquals("3", expression) }
        action("Show cursor navigation").performClick()
        action("Start of amount").performClick()
        ui.onNodeWithText("2").performScrollTo().performClick()
        action("End of amount").performClick()
        action("Show operators").performClick()
        action("Calculate").performClick()
        ui.runOnIdle { assertEquals("23", expression); assertEquals(0, posted) }
        ui.onNodeWithText("Save expense · ₱23.00").performScrollTo().assertIsDisplayed().performClick()
        action("Clear amount").performClick()
        ui.runOnIdle { assertEquals(1, posted); assertEquals("", expression) }
    }
}
