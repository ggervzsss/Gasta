package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.datastore.preferences.core.edit
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.settings.Appearance
import com.ggervzsss.gasta.app.settings.DisplayPreferences
import com.ggervzsss.gasta.ledger.*
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*

class KeypadJourneyTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = returningUserFixture()
    }
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun button(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        val target = matcher and hasClickAction()
        ui.waitUntil(20000) { ui.onAllNodes(target).fetchSemanticsNodes().size == 1 }
        return ui.onNode(target)
    }

    @Test fun holdBackspaceToClearAndSaveOnce() {
        val app = ui.activity.application as GastaApplication
        val store = app.ledger.get()
        val theme = InstrumentationRegistry.getArguments().getString("theme")
        val original = runBlocking { DisplayPreferences.read(app.preferences.data.first()) }
        fun preferences(value: Appearance) = runBlocking {
            app.preferences.edit { DisplayPreferences.write(it, value) }
        }
        try {
            preferences(original.copy(mode = if (theme == "dark") "Dark" else "Light"))
            val before = runBlocking {
                val home = store.home()
                if (!home.active) store.save(home.setup(Instant.now(), ZoneId.systemDefault(), 50000))
                store.home()
            }
            button(hasContentDescription("Manual Expense")).performClick()
            button(hasText("5")).performClick()
            button(hasContentDescription("Backspace")).performTouchInput { longClick() }
            button(hasText("Save expense")).assertIsNotEnabled()
            val key = button(hasText("2"))
            val bounds = key.fetchSemanticsNode().boundsInRoot
            key.performClick()
            button(hasText("Save expense · ₱2.00")).performClick()
            ui.waitUntil(15000) { ui.onAllNodesWithText("Expense saved").fetchSemanticsNodes().isNotEmpty() }
            val message = ui.onNodeWithText("Expense saved").fetchSemanticsNode().boundsInRoot
            val time = button(hasContentDescription("Change date and time")).fetchSemanticsNode().boundsInRoot
            Assert.assertTrue(message.right < time.left)
            Assert.assertTrue(message.bottom <= ui.onNodeWithText("Manual Entry").fetchSemanticsNode().boundsInRoot.top)
            Assert.assertEquals(bounds, key.fetchSemanticsNode().boundsInRoot)
            ui.onRoot().captureFixture("entry-save-$theme")
            button(hasContentDescription("Close expense entry")).performClick()
            button(hasContentDescription("Manual Expense")).assertIsDisplayed()
            Assert.assertEquals(before.position.available - 200, runBlocking { store.home() }.position.available)
        } finally {
            preferences(original)
        }
    }
}
