package com.ggervzsss.gasta.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.accounts.ReorderAccounts
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.entry.Plan
import com.ggervzsss.gasta.app.entry.PlanPanel
import com.ggervzsss.gasta.app.presets.PresetRow
import com.ggervzsss.gasta.app.presets.QuickPanel
import com.ggervzsss.gasta.app.settings.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

class EntryControlsTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = requireFixtureDevice()
    }
    @get:Rule val ui = createComposeRule()
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private fun capture(name: String) {
        ui.waitForIdle()
        captureFixtureWindow("$name-$theme")
    }
    private fun icon(name: String) = ui.onNodeWithContentDescription(name)
    private fun label(name: String) = ui.onNodeWithText(name)
    private fun top(name: String) = label(name).fetchSemanticsNode().boundsInRoot.top

    @Test fun dragAcrossKindsAndUseSameOrderInPayment() {
        val pos = Position(accounts = mapOf(
            "a" to Account("Savings", AccountType.Bank, 12300),
            "b" to Account("Wallet", AccountType.Wallet, 100),
            "c" to Account("Pocket", AccountType.Cash, 200),
        ))
        var result by mutableStateOf<List<String>?>(null)
        ui.setContent {
            GastaTheme(theme == "dark", false) {
                if (result == null) ReorderAccounts(pos.accounts.keys.toList(), pos.accounts, {}) { result = it }
                else ApplyPreferences(Appearance(accountOrder = requireNotNull(result))) {
                    PlanPanel(pos, 100, Plan(), {}) {}
                }
            }
        }
        capture("reorder")
        val distance = top("Pocket") - top("Savings")
        icon("Reorder Savings").performTouchInput { swipe(center, center + Offset(0f, distance), 450) }
        assertTrue(top("Savings") > top("Pocket"))
        icon("Reorder Wallet").performClick()
        label("Move down").performClick()
        label("Save order").performClick()
        assertEquals(listOf("c", "b", "a"), result)
        label("Account").performScrollTo().performClick()
        assertTrue(top("Pocket") < top("Wallet"))
        assertTrue(top("Wallet") < top("Savings"))
        capture("sorted-picker")
    }

    @Test fun currentTimeShortcutKeepsExactTimeAndHonorsTheBudgetDay() {
        val now = System.currentTimeMillis()
        var saved by mutableStateOf<Long?>(null)
        ui.setContent {
            GastaTheme(theme == "dark", false) {
                if (saved == null) TimePanel(now - 60000, now, {}) { saved = it }
                else TimePanel(now - 86400000, now, {},
                    requiredDay = budgetDay(java.time.Instant.ofEpochMilli(now - 86400000)).toString()) {}
            }
        }
        icon("Use current time").performClick()
        ui.waitForIdle()
        assertEquals(now, saved)
        icon("Use current time").assertDoesNotExist()
    }

    @Test fun clockSelectsBothHandsStepsAcrossMidnightAndAcceptsTyping() {
        var result: LocalTime? = null
        ui.setContent {
            GastaTheme(theme == "dark", false) {
                ClockPicker(LocalTime.of(22, 25), {}) { result = it }
            }
        }
        capture("clock")
        icon("Hour dial").performTouchInput { click(Offset(width * .88f, center.y)) }
        icon("Minute dial").performTouchInput { click(Offset(center.x, height * .88f)) }
        icon("Hour").assertTextEquals("03")
        icon("Minute").assertTextEquals("30")
        capture("minutes")
        val y = top("Use time")
        icon("Minute").performTextClearance()
        label("Use time").assertIsNotEnabled()
        assertEquals(y, top("Use time"), 1f)
        icon("Minute").performTextReplacement("60")
        label("Use time").assertIsNotEnabled()
        icon("Minute").performTextReplacement("59")
        icon("Hour").performTextReplacement("11")
        icon("Increase minute").performClick()
        icon("Hour").assertTextEquals("12")
        icon("Minute").assertTextEquals("00")
        label("AM").assertIsSelected()
        icon("Decrease hour").performClick()
        icon("Increase hour").performClick()
        icon("Decrease minute").performClick()
        label("Use time").performClick()
        assertEquals(LocalTime.of(23, 59), ui.runOnIdle { result })
    }

    @Test fun numberHelpDoesNotMoveNextField() {
        ui.setContent {
            GastaTheme(theme == "dark", false) {
                var amount by remember { mutableStateOf("25") }
                Column {
                    GastaField("Amount", amount, { amount = it }, decimal = true, peso = true,
                        problem = if (amount.cents() == null) "Check amount" else null)
                    Text("Next field")
                }
            }
        }
        val before = top("Next field")
        icon("Amount").performTextReplacement("1.2.3")
        assertEquals(before, top("Next field"), 1f)
        icon("Check amount").performClick()
        label("Check amount").assertIsDisplayed()
    }

    @Test fun largePresetAndQuickBalanceStayReadable() {
        val ride = Preset("ride", "Long route from the station to the university", 123456789, icon = "transport")
        val catalog = Catalog(presets = listOf(ride), pins = List(12) { if (it == 0) ride.id else null })
        val position = Position(cashDay = "2027-01-01", cash = 999999999, catalog = catalog)
        var quick by mutableStateOf(true)
        ui.setContent {
            GastaTheme(theme == "dark", false) {
                ApplyPreferences(Appearance(textSize = TextSize.Largest)) {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.systemBarsPadding()) {
                            if (quick) QuickPanel(position, {}, {}, {}, {}, false)
                            else PresetRow(ride, catalog, {})
                        }
                    }
                }
            }
        }
        label(money(position.available)).assertIsDisplayed()
        label("Edit first").assertDoesNotExist()
        label("Search presets and purposes").assertIsDisplayed()
        ui.onNodeWithText(money(ride.cents), useUnmergedTree = true).assertIsDisplayed()
        capture("quick-large")
        ui.runOnIdle { quick = false }
        label(ride.name).assertIsDisplayed()
        label(money(ride.cents)).assertIsDisplayed()
        capture("preset-large")
    }
}
