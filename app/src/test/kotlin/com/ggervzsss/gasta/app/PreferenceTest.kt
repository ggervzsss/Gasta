package com.ggervzsss.gasta.app

import androidx.datastore.preferences.core.*
import com.ggervzsss.gasta.app.reminders.Alerts
import com.ggervzsss.gasta.app.reminders.alertKey
import com.ggervzsss.gasta.app.settings.DisplayPreferencesMigration
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import com.ggervzsss.gasta.app.settings.DisplayPreferences
import com.ggervzsss.gasta.app.settings.TextSize
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class PreferenceTest {
    @Test fun keepEffectiveReminderPrivacyWhenOnlyTheCardCanBeHidden() = runBlocking {
        for (legacy in listOf(null, true, false)) for (details in listOf(false, true)) {
            val alerts = Alerts(enabled = true, loans = true, details = details)
            val old = mutablePreferencesOf(alertKey to Json.encodeToString(alerts))
            if (legacy != null) old[booleanPreferencesKey("mask")] = legacy
            assertTrue(DisplayPreferencesMigration.shouldMigrate(old))
            val saved = DisplayPreferencesMigration.migrate(old).toMutablePreferences()
            assertFalse(DisplayPreferencesMigration.shouldMigrate(saved))
            assertEquals(legacy == true, DisplayPreferences.read(saved).budgetMasked)
            saved[DisplayPreferences.budgetMask] = legacy != true
            assertEquals(alerts.copy(details = details && legacy == false),
                Json.decodeFromString<Alerts>(requireNotNull(saved[alertKey])))
        }
    }

    @Test fun readOldKeysAndKeepDisplaySettingsAcrossRestart() {
        val saved = mutablePreferencesOf(booleanPreferencesKey("mask") to true, booleanPreferencesKey("haptic") to false)
        val migrated = runBlocking { DisplayPreferencesMigration.migrate(saved) }.toMutablePreferences()
        assertFalse(booleanPreferencesKey("haptic") in migrated)
        val before = DisplayPreferences.read(migrated)
        assertTrue(before.budgetMasked)
        assertTrue(before.expenseSuggestions)
        assertTrue(before.spendingPatterns)
        assertTrue(before.spendingEstimates)
        assertEquals(TextSize.Default, before.textSize)
        val updated = before.copy(expenseSuggestions = false, textSize = TextSize.Large, swipe = true,
            spendingPatterns = false, spendingEstimates = false)
        DisplayPreferences.write(migrated, updated)
        assertEquals(updated, DisplayPreferences.read(migrated))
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

    @Test fun removeOnlyRetiredKeysWithoutReapplyingReminderPrivacy() = runBlocking {
        val current = mutablePreferencesOf(
            DisplayPreferences.budgetMask to true,
            DisplayPreferences.orderKey to """["bank","cash"]""",
            alertKey to Json.encodeToString(Alerts(enabled = true, details = true)),
        )
        val enabled = booleanPreferencesKey("haptic")
        val actions = stringSetPreferencesKey("feedbackActions")
        for (old in listOf(
            current.toMutablePreferences().apply { this[enabled] = false },
            current.toMutablePreferences().apply { this[actions] = emptySet() },
            current.toMutablePreferences().apply {
                this[enabled] = true
                this[actions] = setOf("Payment", "Manual")
            },
        )) {
            assertTrue(DisplayPreferencesMigration.shouldMigrate(old))
            val migrated = DisplayPreferencesMigration.migrate(old)
            assertEquals(current, migrated)
            assertFalse(DisplayPreferencesMigration.shouldMigrate(migrated))
        }
    }
}
