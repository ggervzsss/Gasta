package com.ggervzsss.gasta.app

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.widget.*
import com.ggervzsss.gasta.ledger.*
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class WidgetEntryTest {
    @get:Rule val ui = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val store get() = (context as GastaApplication).ledger.get()

    private fun click(matcher: SemanticsMatcher) {
        val target = matcher and hasClickAction()
        ui.waitUntil(20000) { ui.onAllNodes(target).fetchSemanticsNodes().isNotEmpty() }
        ui.onAllNodes(target).onFirst().performClick()
    }

    @Test fun configurationAndReconfigurationPersistOptions() {
        requireFixtureDevice()
        val host = AppWidgetHost(context, 8040)
        val id = host.allocateAppWidgetId()
        try {
            val manager = AppWidgetManager.getInstance(context)
            assertTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName(context, MascotWidget::class.java)))
            val intent = Intent(context, WidgetSetup::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            for (theme in listOf("Glass", "System")) {
                ActivityScenario.launch<WidgetSetup>(intent).use {
                    ui.waitUntil(20000) { ui.onAllNodesWithText("Preview size").fetchSemanticsNodes().isNotEmpty() }
                    val control = ui.onNodeWithText("Preview size")
                    val top = control.fetchSemanticsNode().boundsInRoot.top
                    for (appearance in listOf("Dark", "Light", "Automatic")) {
                        click(hasText(appearance))
                        assertEquals(top, control.fetchSemanticsNode().boundsInRoot.top, 1f)
                    }
                    click(hasText(theme))
                    click(hasText(if (theme == "Glass") "Add widget" else "Save changes"))
                    ui.waitUntil(20000) { context.widgetSettings(id)?.style == theme }
                    ui.waitUntil(20000) { it.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
                }
                assertFalse(requireNotNull(context.widgetSettings(id)).amounts)
            }
        } finally {
            host.deleteHost()
            context.widgets.edit().remove(id.toString()).apply()
        }
    }

    @Test fun swipingDownDismissesBothTabsWithoutRecording() {
        requireFixtureDevice()
        val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
        val key = stringPreferencesKey("appearance")
        var previous: String? = null
        runBlocking {
            context.preferences.edit {
                previous = it[key]
                it[key] = if (theme == "dark") "Dark" else "Light"
            }
        }
        try {
            exerciseTabs(theme)
        } finally {
            runBlocking { context.preferences.edit { p -> previous?.let { p[key] = it } ?: p.remove(key) } }
        }
    }

    private fun exerciseTabs(theme: String) {
        requireFixtureDevice()
        val start = runBlocking { store.home() }
        for (link in listOf(Link.Expense, Link.Quick)) {
            val intent = context.destination(link, null, start.cursor.generation)
            ActivityScenario.launch<FloatingExpense>(intent).use { scenario ->
                ui.waitUntil(20000) { ui.onAllNodesWithText("Add expense").fetchSemanticsNodes().isNotEmpty() }
                val handle = ui.onNodeWithContentDescription("Close expense entry")
                handle.assertIsDisplayed()
                if (link == Link.Expense) {
                    click(hasText("2"))
                    val top = handle.fetchSemanticsNode().boundsInRoot.top
                    val category = ui.onNodeWithText("Category")
                    val left = category.fetchSemanticsNode().boundsInRoot.left
                    category.performTouchInput {
                        swipe(center, center.copy(x = center.x + width * .8f), 160)
                    }
                    ui.onNodeWithText("Quick Add").assertIsSelected()
                    // Sample the incoming page through the snap and the old rebound window.
                    ui.mainClock.autoAdvance = false
                    try {
                        ui.onNodeWithText("Search presets and purposes").performTouchInput {
                            swipe(center, center.copy(x = center.x - width * .82f), 160)
                        }
                        var previous = Float.POSITIVE_INFINITY
                        repeat(12) {
                            ui.mainClock.advanceTimeBy(32)
                            val x = category.fetchSemanticsNode().boundsInRoot.left
                            assertTrue("Category moved from $previous to $x, target $left", x in (left - 1f)..(previous + 1f))
                            assertEquals(top, handle.fetchSemanticsNode().boundsInRoot.top, 1f)
                            previous = x
                        }
                        assertEquals(left, previous, 1f)
                    } finally {
                        ui.mainClock.autoAdvance = true
                    }
                    ui.onNodeWithText("Manual Entry").assertIsSelected()
                    assertEquals(top, handle.fetchSemanticsNode().boundsInRoot.top, 1f)
                    captureFixtureWindow("widget-editor-$theme")
                }
                ui.onNodeWithText("Add expense").performTouchInput {
                    swipe(center, center.copy(y = center.y + height * 14), durationMillis = 300)
                }
                if (link == Link.Expense) {
                    click(hasText("Keep editing"))
                    handle.assertIsDisplayed().performClick()
                    click(hasText("Discard"))
                }
                ui.waitUntil(8000) { scenario.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
                assertEquals(start.cursor, runBlocking { store.home() }.cursor)
            }
        }
    }

    @Test fun manualAndReviewedPresetEachPostExactlyOnce() {
        requireFixtureDevice()
        val initial = runBlocking { store.home() }
        val preset = Preset(newId(), "Sample coffee", 1500)
        val catalog = Catalog(presets = listOf(preset), pins = listOf(preset.id) + List(11) { null })
        // A reusable fixture may have unclaimed cash from a previous test day.
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val opening = if (initial.active) emptyList() else initial.setup(now, zone, 100000).add
        val change = Entry(ChangeCatalog(catalog), now.toEpochMilli(), zone.id)
        runBlocking { store.save(initial.command(add = opening + change)) }
        val start = runBlocking { store.home() }
        val before = start.position.available
        fun launch(action: Link, key: String? = null) = ActivityScenario.launch<FloatingExpense>(
            context.destination(action, key, start.cursor.generation))
        launch(Link.Expense).use {
            click(hasText("2"))
            click(hasText("Save expense", substring = true))
            ui.waitUntil(8000) { ui.onAllNodesWithText("Expense saved").fetchSemanticsNodes().isNotEmpty() }
            ui.waitUntil(20000) { it.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
        }
        assertEquals(before - 200, runBlocking { store.home() }.position.available)
        launch(Link.Quick, "preset-" + preset.id).use { scenario ->
            ui.waitUntil(20000) { ui.onAllNodesWithText("Sample coffee").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithContentDescription("Amount this time").performTextReplacement("30")
            ui.waitForIdle()
            awaitKeyboardResize()
            click(hasContentDescription("Close"))
            click(hasText("Discard"))
            ui.waitUntil(8000) { scenario.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
        }
        assertEquals(before - 200, runBlocking { store.home() }.position.available)
        launch(Link.Quick, "preset-" + preset.id).use {
            ui.waitUntil(20000) { ui.onAllNodesWithText("Sample coffee", substring = true).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(before - 200, runBlocking { store.home() }.position.available)
            click(hasText("Record ₱15.00"))
            ui.waitUntil(8000) { ui.onAllNodesWithText("Undo").fetchSemanticsNodes().isNotEmpty() }
            ui.waitUntil(20000) { it.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
        }
        assertEquals(before - 1700, runBlocking { store.home() }.position.available)
        launch(Link.Quick, "preset-" + preset.id).use {
            click(hasText("Record ₱15.00"))
            click(hasText("Undo"))
            ui.waitUntil(8000) { ui.onAllNodesWithText("Transaction removed").fetchSemanticsNodes().isNotEmpty() }
            ui.waitUntil(20000) { it.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
        }
        assertEquals(before - 1700, runBlocking { store.home() }.position.available)
    }
}
