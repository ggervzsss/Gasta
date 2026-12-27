package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.settings.*
import org.junit.Assert.*
import org.junit.Test

class PersonalizationTest : LedgerScreenFixture() {
    @Test fun switchEachPreferenceAndRestoreInitialValues() {
        val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
        show(dark = theme == "dark") { h, _ ->
            val style by model.appearance.collectAsState()
            Surface {
                style?.let { SettingsScreen(it, model, h.position.catalog, {}, {}, {}, {}, {}) }
            }
        }
        node(hasText("Personalization"))
        val initial = requireNotNull(model.appearance.value)
        fun toggle(label: String, check: (Appearance) -> Boolean) {
            val before = check(requireNotNull(model.appearance.value))
            tap(label)
            ui.waitUntil(8000) { check(requireNotNull(model.appearance.value)) != before }
        }
        try {
            toggle("Expense suggestions") { it.expenseSuggestions }
            toggle("Spending patterns") { it.spendingPatterns }
            toggle("Spending estimates") { it.spendingEstimates }
            captureFixtureWindow("settings-personalization-$theme")
            assertEquals(1L, model.home.value?.cursor?.revision)
        } finally {
            model.preferences(initial)
            ui.waitUntil(8000) { model.appearance.value == initial }
        }
    }
}
