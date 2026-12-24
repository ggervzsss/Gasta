package com.ggervzsss.gasta.app.settings

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import com.ggervzsss.gasta.app.reminders.Alerts
import com.ggervzsss.gasta.app.reminders.alertKey
import kotlinx.serialization.json.Json

internal object BudgetVisibilityMigration : DataMigration<Preferences> {
    private val legacy = booleanPreferencesKey("mask")

    override suspend fun shouldMigrate(currentData: Preferences) = currentData[DisplayPreferences.budgetMask] == null

    override suspend fun migrate(currentData: Preferences): Preferences = currentData.toMutablePreferences().apply {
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
