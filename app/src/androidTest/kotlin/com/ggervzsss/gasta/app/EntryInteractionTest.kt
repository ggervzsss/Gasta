package com.ggervzsss.gasta.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.entry.Part
import com.ggervzsss.gasta.app.entry.Plan
import com.ggervzsss.gasta.app.entry.PlanPanel
import com.ggervzsss.gasta.app.entry.Role
import com.ggervzsss.gasta.app.presets.QuickPanel
import com.ggervzsss.gasta.ledger.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** An empty ComponentActivity and inline fixtures. Never opens an existing ledger or draft store. */
@RunWith(AndroidJUnit4::class)
class EntryInteractionTest {
    @get:Rule val ui = createComposeRule()

    private fun tap(name: String) {
        ui.onNode(hasText(name) and hasClickAction()).performScrollTo().performClick()
    }

    @Test fun v15v40MixedPaymentSurvivesSavedStateWithLargeText() {
        val restore = StateRestorationTester(ui)
        val wallet = Account("Wallet",AccountType.Wallet,50000)
        val position = Position(accounts = mapOf("wallet" to wallet),cashDay = "2027-01-01",cash = 50000)
        var result: Plan? = null
        val initial = Plan(portions = mapOf("wallet" to "90"),
            people = listOf(Part(Role.Borrow,"Sam","50"),Part(Role.Advance,"Jo","60")))
        restore.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density,1.5f)) {
                GastaTheme(false,false) {
                    PlanPanel(position,20000,initial,{}) { result = it }
                }
            }
        }
        val walletField = hasSetTextAction() and hasContentDescription("Wallet")
        ui.onNode(walletField).performTextReplacement("80")
        ui.onNode(hasSetTextAction() and hasText("Jo")).performTextReplacement("Joanna")
        restore.emulateSavedInstanceStateRestore()
        ui.onNode(walletField).assertTextContains("80")
        ui.onNode(hasSetTextAction() and hasText("Joanna")).assertExists()
        ui.onNode(walletField).performTextReplacement("90")
        tap("Done")
        val purchase = requireNotNull(result).purchase(20000,null)
        assertEquals(14000,purchase.personal)
        assertEquals(mapOf(CASH to 6000L,"wallet" to 9000L),purchase.sources)
        assertEquals("Sam",purchase.borrowed.single().person)
        assertEquals("Joanna",purchase.advanced.single().person)
        assertEquals(initial.people.last().id,purchase.advanced.single().id)
    }

    @Test fun v05v14PinnedGapsSearchAndConfirmation() {
        val a = Preset("fare","Jeepney",4500,note = "Ride home")
        val b = Preset("snack","Banana",1200,category = "food")
        val p = Position(cashDay = "2027-01-01", cash = 15000,
            reserves = mapOf("fare" to Reserve("Commute",3000,a.id),"other" to Reserve("Lunch",10000,null)),
            catalog = Catalog(presets = listOf(a,b),pins = List(12) { if (it == 1) a.id else null }))
        var position: Int? = null
        val posted = mutableListOf<Purchase>()
        ui.setContent {
            GastaTheme(true,false) {
                QuickPanel(p, { expense ->
                    posted.add(expense.quote.purchase.copy(supplementConfirmed = expense.confirmed))
                }, { slot,_ -> position = slot }, {}, {}, false)
            }
        }
        ui.onNodeWithContentDescription("Position 1").performClick()
        assertEquals(0,position)
        ui.onAllNodesWithText("Jeepney").assertCountEquals(1)
        ui.onNodeWithText("Jeepney").performClick()
        assertTrue(posted.isEmpty())
        ui.onNodeWithText("₱30.00").assertExists()
        ui.onNodeWithText("₱15.00").assertExists()
        ui.onNodeWithText("₱5.00").assertExists()
        tap("Confirm and use free cash")
        assertEquals(3000,posted.single().reservedCents)
        assertTrue(posted.single().supplementConfirmed)
        ui.onNode(hasSetTextAction()).performTextReplacement("Food")
        ui.onNodeWithText("Banana").performClick()
        assertEquals("snack",posted.last().preset)
        assertEquals(2,posted.size)
        ui.onNode(hasSetTextAction()).performTextReplacement("ride")
        ui.onNodeWithText("Jeepney").assertExists()
    }
}
