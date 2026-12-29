package com.ggervzsss.gasta.app

import androidx.activity.BackEventCompat
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Run after FirstDayTest, on a clean synthetic ledger with no saved drafts. */
@RunWith(AndroidJUnit4::class)
class BackInterruptionTest {
    companion object {
        @JvmStatic @BeforeClass fun requireIsolatedFixture() = returningUserFixture()
    }
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun node(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(60000) { ui.onAllNodes(matcher).fetchSemanticsNodes().size == 1 }
        return ui.onNode(matcher)
    }

    private fun button(label: String) = node(hasText(label) and hasClickAction())
    private fun home() = node(hasText("₱420.00")).assertIsDisplayed()
    private fun open() = node(hasContentDescription("Manual Expense")).performClick()

    @Test fun v15PredictiveCancelRecreationAndCommitPreserveDraftOnly() {
        home()
        assertEquals(expectedTestTarget(),ui.activity.packageName)
        val ledger = (ui.activity.application as GastaApplication).ledger.get()
        val before = runBlocking { ledger.home() }
        open()
        button("7").performClick()
        button("3").performClick()
        val save = "Save expense · ₱73.00"
        button(save).assertIsEnabled()
        fun begin(): androidx.activity.OnBackPressedDispatcher {
            val dispatcher = ui.activity.onBackPressedDispatcher
            ui.runOnIdle {
                dispatcher.dispatchOnBackStarted(
                    BackEventCompat(0f,400f,0f,BackEventCompat.EDGE_LEFT))
            }
            ui.runOnIdle {
                dispatcher.dispatchOnBackProgressed(
                    BackEventCompat(240f,400f,0.62f,BackEventCompat.EDGE_LEFT))
            }
            return dispatcher
        }
        val first = begin()
        ui.runOnIdle { first.dispatchOnBackCancelled() }
        button(save).assertIsDisplayed()
        ui.activityRule.scenario.recreate()
        button(save).assertIsEnabled()
        val next = begin()
        ui.runOnIdle { next.onBackPressed() }
        button("Keep editing").performClick()
        button(save).assertIsDisplayed()
        node(hasContentDescription("Close expense entry")).performClick()
        button("Discard").performClick()
        home()
        open()
        ui.onNodeWithText("Resume draft").assertDoesNotExist()
        button("Save expense").assertIsNotEnabled()
        node(hasContentDescription("Close expense entry")).performClick()
        home()
        assertEquals(before,runBlocking { ledger.home() })
    }
}
