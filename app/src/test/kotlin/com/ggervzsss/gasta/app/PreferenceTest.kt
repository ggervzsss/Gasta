package com.ggervzsss.gasta.app

import androidx.datastore.preferences.core.*
import com.ggervzsss.gasta.app.reminders.Alerts
import com.ggervzsss.gasta.app.reminders.alertKey
import com.ggervzsss.gasta.app.settings.BudgetVisibilityMigration
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import com.ggervzsss.gasta.app.settings.DisplayPreferences
import com.ggervzsss.gasta.app.settings.Feedback
import com.ggervzsss.gasta.app.settings.TextSize
import com.ggervzsss.gasta.app.settings.feedback
import com.ggervzsss.gasta.ledger.*
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class PreferenceTest {
    @Test fun keepEffectiveReminderPrivacyWhenOnlyTheCardCanBeHidden() = runBlocking {
        for (legacy in listOf(null, true, false)) for (details in listOf(false, true)) {
            val alerts = Alerts(enabled = true, loans = true, details = details)
            val old = mutablePreferencesOf(alertKey to Json.encodeToString(alerts))
            if (legacy != null) old[booleanPreferencesKey("mask")] = legacy
            assertTrue(BudgetVisibilityMigration.shouldMigrate(old))
            val saved = BudgetVisibilityMigration.migrate(old).toMutablePreferences()
            assertFalse(BudgetVisibilityMigration.shouldMigrate(saved))
            assertEquals(legacy == true, DisplayPreferences.read(saved).budgetMasked)
            saved[DisplayPreferences.budgetMask] = legacy != true
            assertEquals(alerts.copy(details = details && legacy == false),
                Json.decodeFromString<Alerts>(requireNotNull(saved[alertKey])))
        }
    }

    @Test fun readOldKeysAndKeepNewHapticSettingsAcrossRestart() {
        val saved = mutablePreferencesOf(booleanPreferencesKey("mask") to true, booleanPreferencesKey("haptic") to false)
        val migrated = runBlocking { BudgetVisibilityMigration.migrate(saved) }.toMutablePreferences()
        val before = DisplayPreferences.read(migrated)
        assertTrue(before.budgetMasked)
        assertTrue(before.expenseSuggestions)
        assertTrue(before.spendingPatterns)
        assertTrue(before.spendingEstimates)
        assertFalse(before.allows(Feedback.Payment))
        assertEquals(TextSize.Default, before.textSize)
        val updated = before.copy(haptic = true, expenseSuggestions = false, textSize = TextSize.Large, swipe = true,
            spendingPatterns = false, spendingEstimates = false,
            feedback = setOf(Feedback.Payment, Feedback.HoldMenu))
        DisplayPreferences.write(migrated, updated)
        assertEquals(updated, DisplayPreferences.read(migrated))
        assertFalse(updated.allows(Feedback.Keypad))
        assertTrue(updated.allows(Feedback.Payment))
        assertFalse(updated.darkAt(LocalTime.parse("06:00")))
        assertTrue(updated.darkAt(LocalTime.parse("18:00")))
        assertTrue(updated.darkAt(LocalTime.MIDNIGHT))
    }

    @Test fun olderOptOutAlsoDisablesNewSuggestionsUntilExplicitlyEnabled() {
        val saved = mutablePreferencesOf(booleanPreferencesKey("expenseSuggestions") to false)
        val old = DisplayPreferences.read(saved)
        assertFalse(old.transactionSuggestions)
        assertFalse(old.peopleSuggestions)
        val updated = old.copy(transactionSuggestions = true)
        DisplayPreferences.write(saved, updated)
        assertEquals(updated, DisplayPreferences.read(saved))
    }

    @Test fun masterSwitchAndIndividualActionsGateAllFeedbackIndependently() {
        val saved = mutablePreferencesOf()
        val defaults = DisplayPreferences.read(saved)
        assertFalse(defaults.allows(Feedback.Keypad))
        assertEquals(Feedback.entries.toSet() - Feedback.Keypad, Feedback.entries.filter(defaults::allows).toSet())
        for (action in Feedback.entries) {
            val only = defaults.copy(feedback = setOf(action))
            DisplayPreferences.write(saved, only.copy(haptic = false))
            val muted = DisplayPreferences.read(saved)
            assertTrue(Feedback.entries.none(muted::allows))
            assertEquals(listOf(action), Feedback.entries.filter(muted.copy(haptic = true)::allows))
        }
        DisplayPreferences.write(saved, defaults.copy(feedback = emptySet()))
        assertTrue(Feedback.entries.none(DisplayPreferences.read(saved)::allows))
    }

    @Test fun groupCarryWithBudgetFeedbackAndIgnoreConfigurationEdits() {
        fun kind(vararg actions: Action) =
            Command("test", 0, "2027-01-01", add = actions.map { Entry(it, 123456, "Asia/Manila") }).feedback()
        assertEquals(Feedback.Manual, kind(Purchase(1)))
        assertEquals(Feedback.Quick, kind(Purchase(1, preset = "quick")))
        assertEquals(Feedback.Payment, kind(Purchase(1, billCycle = "bill")))
        assertEquals(Feedback.Budget, kind(Claim("2026-12-31", "savings", 1), Start(100)))
        assertEquals(Feedback.Transfer, kind(Move(mapOf(CASH to 5L), "bank")))
        assertEquals(Feedback.Budget, kind(Claim("2026-12-31", "bank", 10)))
        assertEquals(Feedback.Quick, kind(Purchase(1, reserve = "fare")))
        assertEquals(Feedback.Payment, kind(Repay("loan", 10)))
        assertEquals(Feedback.Transfer, kind(External("bank", 10, FlowKind.Deposit)))
        assertEquals(Feedback.Budget, kind(External(CASH, 10, FlowKind.Increase)))
        assertNull(Command("test", 1, "2027-01-01", remove = listOf("undo")).feedback())
        assertNull(kind(ChangeCatalog(Catalog())))
    }
}
