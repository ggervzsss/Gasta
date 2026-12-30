package com.ggervzsss.gasta.app

import androidx.datastore.preferences.core.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.app.settings.DisplayPreferencesMigration
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class GuideProgressTest {
    @Test fun onlyFreshPreferencesStartTheIntroduction() = runBlocking {
        val migration = GuideProgress.initialize
        val empty = emptyPreferences()
        val fresh = DisplayPreferencesMigration.migrate(migration.migrate(empty))
        assertTrue(GuideProgress.read(fresh).welcome)
        assertFalse(migration.shouldMigrate(fresh))
        val existing = DisplayPreferencesMigration.migrate(empty)
        val upgraded = migration.migrate(existing)
        assertEquals(GuideProgress(), GuideProgress.read(upgraded))
        existing.asMap().forEach { (key, value) -> assertEquals(value, upgraded.asMap()[key]) }
    }

    @Test fun visitsSurviveRelaunchAndTurningOffTipsSuppressesUnseenPages() {
        val data = mutablePreferencesOf()
        val progress = GuideProgress(enabled = true, seen = setOf(Tour.Start.name))
        progress.save(data)
        assertFalse(GuideProgress.read(data).pending(Tour.Start))
        assertTrue(GuideProgress.read(data).pending(Tour.Entry))
        progress.copy(enabled = false).save(data)
        assertTrue(Tour.entries.none(GuideProgress.read(data)::pending))
        GuideProgress(enabled = true).save(data)
        assertTrue(Tour.entries.all(GuideProgress.read(data)::pending))
    }

    @Test fun directActionsNeverShowAnUnrelatedTour() {
        assertNull(tourFor(LoanReminder("loan"), false))
        assertNull(tourFor(BillReminder("bill"), false))
        assertNull(tourFor(History, true))
        assertNull(tourFor(Presets(edit = "preset"), true))
        assertEquals(Tour.Entry, tourFor(Home, true))
        assertEquals(Tour.Options, tourFor(Settings, false))
    }
}
