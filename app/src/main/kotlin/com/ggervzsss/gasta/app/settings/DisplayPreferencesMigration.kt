package com.ggervzsss.gasta.app.settings

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.ggervzsss.gasta.app.reminders.Alerts
import com.ggervzsss.gasta.app.reminders.alertKey
import kotlinx.serialization.json.Json

internal object DisplayPreferencesMigration : DataMigration<Preferences> {
    private val legacy = booleanPreferencesKey("mask")
    private val oldHaptic = booleanPreferencesKey("haptic")
    private val oldActions = stringSetPreferencesKey("feedbackActions")

    override suspend fun shouldMigrate(currentData: Preferences) =
        currentData[DisplayPreferences.budgetMask] == null || oldHaptic in currentData || oldActions in currentData

    override suspend fun migrate(currentData: Preferences): Preferences = currentData.toMutablePreferences().apply {
        remove(oldHaptic)
        remove(oldActions)
        // Never reapply the old reminder privacy defaults to upgraded accounts.
        if (DisplayPreferences.budgetMask in currentData) return@apply

        val hidden = currentData[legacy]
        if (hidden != null) remove(legacy)
        this[DisplayPreferences.budgetMask] = hidden == true
        // Earlier versions also redacted reminders when the old key was absent.
        if (hidden != false) this[alertKey]?.let { raw ->
            val alerts = try { Json.decodeFromString<Alerts>(raw) } catch (_: IllegalArgumentException) {
                return@apply
            }
            if (alerts.details) this[alertKey] = Json.encodeToString(alerts.copy(details = false))
        }
    }

    override suspend fun cleanUp() = Unit
}
