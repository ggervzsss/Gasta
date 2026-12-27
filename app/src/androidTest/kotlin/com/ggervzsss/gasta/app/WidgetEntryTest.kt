package com.ggervzsss.gasta.app

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.widget.*
import com.ggervzsss.gasta.ledger.*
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
        val start = runBlocking { store.home() }
        for (link in listOf(Link.Expense, Link.Quick)) {
            val intent = context.destination(link, null, start.cursor.generation)
            ActivityScenario.launch<FloatingExpense>(intent).use { scenario ->
                ui.waitUntil(20000) { ui.onAllNodesWithText("Add expense").fetchSemanticsNodes().isNotEmpty() }
                if (link == Link.Expense) click(hasText("2"))
                ui.onNodeWithText("Add expense").performTouchInput {
                    swipe(center, center.copy(y = center.y + height * 14), durationMillis = 300)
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
        val now = System.currentTimeMillis()
        val actions = listOfNotNull(if (initial.active) null else Start(100000), ChangeCatalog(catalog))
        runBlocking { store.save(initial.command(add = actions.map { Entry(it, now, "UTC") })) }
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
