package com.ggervzsss.gasta.app.guide

import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.*

/** Keep page visits on this installation, independent of ledger replacements and portable backups. */
internal data class GuideProgress(
    val welcome: Boolean = false,
    val enabled: Boolean = false,
    val seen: Set<String> = emptySet(),
) {
    fun pending(page: Tour) = enabled && !welcome && page.name !in seen

    fun save(p: MutablePreferences) {
        p[intro] = welcome
        p[guides] = enabled
        p[visits] = seen
    }

    companion object {
        private val intro = booleanPreferencesKey("showWelcome")
        private val guides = booleanPreferencesKey("pageGuides")
        private val visits = stringSetPreferencesKey("visitedGuides")

        fun read(p: Preferences) = GuideProgress(
            p[intro] == true, p[guides] == true, p[visits].orEmpty(),
        )

        // Run before the first default display preference is inserted. Older installations
        // already have preferences, even if the user has never started a budget.
        val initialize = object : DataMigration<Preferences> {
            override suspend fun shouldMigrate(currentData: Preferences) = currentData[intro] == null

            override suspend fun migrate(currentData: Preferences) = currentData.toMutablePreferences().apply {
                GuideProgress(welcome = currentData.asMap().isEmpty()).save(this)
            }

            override suspend fun cleanUp() = Unit
        }
    }
}
