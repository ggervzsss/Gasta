package com.ggervzsss.gasta.app

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import kotlinx.coroutines.CompletableDeferred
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

    @Test fun previewPairsTheLastBitmapWithItsBoundsAndRejectsFailedRenders() {
        requireFixtureDevice()
        val dark = InstrumentationRegistry.getArguments().getString("theme") == "dark"
        val first = PreviewRequest(WidgetOptions(), 80, 76, dark)
        val next = first.copy(width = 160, height = 152)
        val last = next.copy(width = 320)
        val current = mutableStateOf(first)
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val output = java.util.concurrent.atomic.AtomicReference<PreviewFrame>()
        ui.setContent {
            val target = current.value
            val frame = rememberPreview(target) {
                if (target == next) {
                    started.complete(Unit)
                    gate.await()
                }
                if (target.options.style == "Glass") throw java.io.IOException()
                Panel(context, Kind.Mascot, target.options, target.width, target.height, target.dark)
            }
            SideEffect { output.set(frame) }
        }
        ui.waitUntil(10000) { output.get()?.readyFor(first) == true }
        ui.runOnIdle { current.value = next }
        ui.waitUntil(5000) { started.isCompleted }
        assertFalse(output.get().readyFor(next))
        assertEquals(first, output.get().request)
        assertEquals(first.width, output.get().panel?.width)
        ui.runOnIdle { current.value = last }
        ui.waitUntil(5000) { output.get().readyFor(last) }
        gate.complete(Unit)
        ui.waitForIdle()
        assertEquals(last.width, output.get().panel?.width)
        val failed = last.copy(options = last.options.copy(style = "Glass"))
        ui.runOnIdle { current.value = failed }
        ui.waitUntil(5000) { output.get().request == failed }
        assertFalse(output.get().readyFor(failed))
        assertNull(output.get().panel)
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
            ActivityScenario.launch<WidgetSetup>(intent).use { scenario ->
                click(hasText("Glass"))
                click(hasText("Cancel"))
                click(hasText("Keep editing"))
                ui.onNodeWithText("Glass").assertIsSelected()
                awaitKeyboardResize()
                val runner = InstrumentationRegistry.getInstrumentation()
                // The accessibility root can lag behind a dismissed dialog. Check the
                // actual setup window before sending a system Back key to the device.
                ui.waitUntil(5000) {
                    var focused = false
                    scenario.onActivity {
                        focused = it.packageName == expectedTestTarget() && it.window.decorView.hasWindowFocus()
                    }
                    focused
                }
                runner.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
                click(hasText("Discard"))
                ui.waitUntil(8000) { scenario.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
                assertNull(context.widgetSettings(id))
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
                    for (size in listOf("1×1", "2×2", "4×2", "1×1", "4×2")) {
                        click(hasText(size))
                        ui.waitForIdle()
                        assertEquals(top, control.fetchSemanticsNode().boundsInRoot.top, 1f)
                    }
                    click(hasText(theme))
                    val save = hasText(if (theme == "Glass") "Add widget" else "Save changes") and isEnabled()
                    ui.waitUntil(10000) { ui.onAllNodes(save).fetchSemanticsNodes().isNotEmpty() }
                    ui.onNodeWithText("4×2").assertIsSelected()
                    click(save)
                    ui.waitUntil(20000) { context.widgetSettings(id)?.style == theme }
                    ui.waitUntil(20000) { it.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
                }
                assertFalse(requireNotNull(context.widgetSettings(id)).amounts)
            }
            ActivityScenario.launch<WidgetSetup>(intent).use { scenario ->
                click(hasText("1×1"))
                click(hasText("Glass"))
                click(hasText("System"))
                click(hasText("Cancel"))
                ui.waitUntil(8000) { scenario.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
            }
            assertEquals("System", context.widgetSettings(id)?.style)
        } finally {
            host.deleteHost()
            context.widgets.edit().remove(id.toString()).apply()
        }
    }

    @Test fun paymentBodySwipeKeepsTheWidgetAndUnfinishedAmount() = withWidgetTheme {
        val start = runBlocking { store.home() }
        val intent = context.destination(Link.Expense, null, start.cursor.generation)
        ActivityScenario.launch<FloatingExpense>(intent).use { scenario ->
            click(hasText("2"))
            click(hasText("Payment"))
            click(hasText("Borrowed"))
            val grip = ui.onNodeWithContentDescription("Close")
            grip.performTouchInput {
                swipe(center.copy(y = height * 2.1f), center.copy(y = height * 4f), 300)
            }
            ui.onNodeWithText("One source").assertIsDisplayed()
            grip.performClick()
            click(hasContentDescription("Close expense entry"))
            click(hasText("Keep editing"))
            ui.onNodeWithText("Save expense · ₱2.00").assertExists()
            click(hasContentDescription("Close expense entry"))
            click(hasText("Discard"))
            ui.waitUntil(8000) { scenario.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
            assertEquals(start.cursor, runBlocking { store.home() }.cursor)
        }
    }

    @Test fun swipingDownDismissesBothTabsWithoutRecording() = withWidgetTheme(::exerciseTabs)

    private fun withWidgetTheme(test: (String) -> Unit) {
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
            test(theme)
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

    @Test fun secondShortcutRespectsUnfinishedInputAndOpensTheRequestedPreset() = withWidgetTheme {
        val preset = preparePreset()
        val start = runBlocking { store.home() }
        // ActivityScenario matches lifecycle events by launch action. Start
        // on Quick Add and switch to Manual before opening a specific preset.
        val original = context.destination(Link.Quick, null, start.cursor.generation)
        val next = context.destination(Link.Quick, "preset-" + preset.id, start.cursor.generation)
        ActivityScenario.launch<FloatingExpense>(original).use { scenario ->
            click(hasText("Manual Entry"))
            click(hasText("2"))
            scenario.onActivity { it.startActivity(next) }
            click(hasText("Keep editing"))
            ui.onNodeWithText("₱2").assertIsDisplayed()
            scenario.onActivity { it.startActivity(next) }
            click(hasText("Discard"))
            ui.waitUntil(8000) { ui.onAllNodesWithText("Sample coffee").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Review expense").assertIsDisplayed()
            click(hasContentDescription("Close"))
            ui.waitUntil(8000) { scenario.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
        }
        assertEquals(start.cursor, runBlocking { store.home() }.cursor)
    }

    private fun preparePreset(): Preset {
        val initial = runBlocking { store.home() }
        val preset = Preset(newId(), "Sample coffee", 1500)
        val catalog = Catalog(presets = listOf(preset), pins = listOf(preset.id) + List(11) { null })
        // A reusable fixture may have unclaimed cash from a previous test day.
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        val opening = if (initial.active) emptyList() else initial.setup(now, zone, 100000).add
        val change = Entry(ChangeCatalog(catalog), now.toEpochMilli(), zone.id)
        runBlocking { store.save(initial.command(add = opening + change)) }
        return preset
    }

    @Test fun quickSaveAndUndoBothReturnToTheUnfinishedManualExpense() = withWidgetTheme {
        val preset = preparePreset()
        val start = runBlocking { store.home() }
        ActivityScenario.launch<FloatingExpense>(context.destination(Link.Expense, null, start.cursor.generation)).use { scenario ->
            click(hasText("2"))
            val handle = ui.onNodeWithContentDescription("Close expense entry")
            val id = handle.fetchSemanticsNode().id
            for (undo in listOf(true, false)) {
                click(hasText("Quick Add"))
                click(hasText(preset.name))
                click(hasText("Record ₱15.00"))
                ui.waitUntil(8000) { ui.onAllNodesWithText("Undo").fetchSemanticsNodes().isNotEmpty() }
                assertEquals(id, handle.fetchSemanticsNode().id)
                if (undo) {
                    click(hasText("Undo"))
                    // The draft can already be visible while Room is still reversing the purchase.
                    ui.waitUntil(8000) { ui.onAllNodesWithText("Transaction removed").fetchSemanticsNodes().isNotEmpty() }
                }
                ui.waitUntil(20000) { ui.onAllNodesWithText("₱2").fetchSemanticsNodes().isNotEmpty() }
                ui.onNodeWithText("Manual Entry").assertIsSelected()
                assertEquals(id, handle.fetchSemanticsNode().id)
                val spent = if (undo) 0L else preset.cents
                assertEquals(start.position.available - spent, runBlocking { store.home() }.position.available)
            }
            click(hasContentDescription("Close expense entry"))
            click(hasText("Keep editing"))
            ui.onNodeWithText("₱2").assertIsDisplayed()
            click(hasContentDescription("Close expense entry"))
            click(hasText("Discard"))
            ui.waitUntil(8000) { scenario.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
        }
        assertEquals(start.position.available - preset.cents, runBlocking { store.home() }.position.available)
    }

    @Test fun manualAndReviewedPresetEachPostExactlyOnce() = withWidgetTheme {
        val preset = preparePreset()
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
