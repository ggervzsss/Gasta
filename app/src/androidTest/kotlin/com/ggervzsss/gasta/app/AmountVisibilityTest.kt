package com.ggervzsss.gasta.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import com.ggervzsss.gasta.app.design.GastaTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AmountVisibilityTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()

    @Test fun grantEndsOnLeavingTheAppAndOnReturningToMaskedHome() {
        var permanent = false
        ui.setContent {
            GastaTheme(false, false) {
                var task by remember { mutableStateOf(false) }
                AmountVisibility(masked = !permanent, requiresAmount = task, cancel = { task = false },
                    alwaysShow = { permanent = true }) {
                    if (!task) Button({ task = true }) { Text("Account") }
                    else Column {
                        var value by rememberSaveable { mutableStateOf("₱15") }
                        Text(value)
                        Button({ value = "₱25" }) { Text("Edit") }
                        Button({ task = false }) { Text("Finish") }
                    }
                }
            }
        }
        fun tap(label: String) = ui.onNodeWithText(label).performClick()
        tap("Account")
        ui.onNodeWithText("₱15").assertDoesNotExist()
        tap("Show for this task")
        tap("Edit")
        ui.onNodeWithText("₱25").assertIsDisplayed()
        ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.onNodeWithText("₱25", useUnmergedTree = true).assertDoesNotExist()
        tap("Show for this task")
        ui.onNodeWithText("₱25").assertIsDisplayed()
        tap("Finish")
        tap("Account")
        ui.onNodeWithText("Show for this task").assertIsDisplayed()
        tap("Cancel")
        ui.onNodeWithText("Account").assertIsDisplayed()
        assertFalse(permanent)
    }

    @Test fun maskingAllowsHistoryAndSettingsButProtectsFinancialEditors() {
        assertTrue(Home.canBrowseMasked())
        assertTrue(History.canBrowseMasked())
        assertTrue(Settings.canBrowseMasked())
        listOf(Accounts, Loans, Bills, Reports, Groups, Sheets, Recovery, Funds(null, null), Presets()).forEach {
            assertFalse(it.canBrowseMasked())
        }
    }
}
