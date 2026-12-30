package com.ggervzsss.gasta.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.datastore.preferences.core.edit
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.settings.Appearance
import com.ggervzsss.gasta.app.settings.DisplayPreferences
import com.ggervzsss.gasta.app.settings.Feedback
import com.ggervzsss.gasta.ledger.*
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.*

class HapticJourneyTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = returningUserFixture()
    }
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun button(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        val target = matcher and hasClickAction()
        ui.waitUntil(20000) { ui.onAllNodes(target).fetchSemanticsNodes().size == 1 }
        return ui.onNode(target)
    }

    // Keep the sequence identical so device vibration traces can be compared between runs.
    @Test fun allEnabled() = exercise(Feedback.entries.toSet())
    @Test fun onlySaves() = exercise(Feedback.saves.toSet())
    @Test fun masterOff() = exercise(Feedback.entries.toSet(), enabled = false)

    private fun exercise(selected: Set<Feedback>, enabled: Boolean = true) {
        val app = ui.activity.application as GastaApplication
        val store = app.ledger.get()
        val theme = InstrumentationRegistry.getArguments().getString("theme")
        val original = runBlocking { DisplayPreferences.read(app.preferences.data.first()) }
        fun preferences(value: Appearance) = runBlocking {
            app.preferences.edit { DisplayPreferences.write(it, value) }
        }
        try {
            preferences(Appearance(mode = if (theme == "dark") "Dark" else "Light",
                haptic = enabled, feedback = selected))
            val before = runBlocking {
                val home = store.home()
                if (!home.active) store.save(home.setup(Instant.now(), ZoneId.systemDefault(), 50000))
                store.home()
            }
            button(hasContentDescription("Manual Expense")).performClick()
            button(hasText("5")).performClick()
            button(hasContentDescription("Backspace")).performTouchInput { longClick() }
            button(hasText("Save expense")).assertIsNotEnabled()
            button(hasText("2")).performClick()
            button(hasText("Save expense · ₱2.00")).performClick()
            ui.waitUntil(15000) { ui.onAllNodesWithText("Expense saved").fetchSemanticsNodes().isNotEmpty() }
            button(hasContentDescription("Close expense entry")).performClick()
            button(hasContentDescription("Manual Expense")).assertIsDisplayed()
            Assert.assertEquals(before.position.available - 200, runBlocking { store.home() }.position.available)
        } finally {
            preferences(original)
        }
    }
}
