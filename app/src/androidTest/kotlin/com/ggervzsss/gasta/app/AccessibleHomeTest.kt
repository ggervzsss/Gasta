package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.home.HomeScreen
import com.ggervzsss.gasta.ledger.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** No system settings changes. Force stopped motion and enlarged type within the test composition only. */
@RunWith(AndroidJUnit4::class)
class AccessibleHomeTest {
    @get:Rule val ui = createComposeRule(ComposeUiTestConfig(effectContext = object : MotionDurationScale {
        override val scaleFactor = 0f
    }))

    @Test fun v15LargeAmountFitsCompactHomeWithReducedMotionAndMasking() {
        val date = "2027-01-01"
        val total = 123456789012345L
        val p = Position(cashDay = date, cash = total)
        val home = Dashboard(Cursor(newId(), position = p),date,emptyList())
        var manual = 0
        ui.setContent {
            var masked by remember { mutableStateOf(false) }
            var menu by remember { mutableStateOf(false) }
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density,2f)) {
                GastaTheme(true,false) {
                    HomeScreen(home,masked,onMask = { masked = !masked }, onSettings = {},
                        budgetForm = {},onAccounts = {},onAdd = {},onDecrease = {},
                        onTransfer = {},onHistory = {},onReceipt = {},onBudget = {},
                        onEntry = { manual++ },onMenu = { menu = true }, modifier = Modifier.widthIn(max = 320.dp),
                        menuOpen = menu, onDismissMenu = { menu = false })
                }
            }
        }
        ui.onNodeWithContentDescription("Greet Gasta mascot").assertDoesNotExist()
        ui.onNodeWithContentDescription("Walk Gasta mascot with umbrella").assertDoesNotExist()
        ui.onNodeWithContentDescription("Fly Gasta mascot").assertDoesNotExist()
        ui.onNodeWithText("Gasta").assertIsDisplayed()
        ui.onNodeWithContentDescription("Settings").assertIsDisplayed().assertHasClickAction()
        val layouts = mutableListOf<TextLayoutResult>()
        ui.onNodeWithText(money(total), useUnmergedTree = true).assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { assertTrue(it(layouts)) }
        assertFalse(layouts.single().hasVisualOverflow)
        for (button in listOf("Manual Expense","Budget Options","App Menu")) {
            ui.onNodeWithContentDescription(button).assertIsDisplayed().assertHasClickAction()
                .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        }
        ui.onNodeWithContentDescription("App Menu").performClick()
        ui.onNodeWithText("History").assertIsDisplayed()
        ui.onNodeWithContentDescription("Close App Menu").performClick()
        ui.onNodeWithText("History").assertDoesNotExist()
        ui.onNodeWithContentDescription("Hide budget amounts").performClick()
        ui.onNodeWithText(money(total),useUnmergedTree = true).assertDoesNotExist()
        ui.onNodeWithContentDescription("Show budget amounts").performClick()
        ui.onNodeWithText(money(total), useUnmergedTree = true).assertIsDisplayed()
        ui.onNodeWithContentDescription("Manual Expense").performClick()
        ui.runOnIdle { assertEquals(1,manual) }
    }
}
