package com.ggervzsss.gasta.app

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.widget.*
import com.ggervzsss.gasta.app.settings.Accent
import com.ggervzsss.gasta.app.settings.Look
import com.ggervzsss.gasta.app.settings.ThemeOptions
import com.ggervzsss.gasta.app.settings.WidgetFinish
import com.ggervzsss.gasta.app.settings.WidgetMode
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.RoomLedger
import java.time.Clock
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class WidgetHostTest {
    // Some launchers freeze background instrumentation during the full bitmap
    // matrix. Keep the disposable host visible without changing power settings.
    @get:Rule val ui = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext.applicationContext

    @Test fun renderAllSizesAndThemes() = runBlocking {
        requireFixtureDevice()
        ui.setContent { Text("Gasta · Checking widget layouts") }
        val name = "widgets-" + newId() + ".db"
        val instant = java.time.Instant.parse("2026-12-26T06:30:00Z")
        val store = RoomLedger.open(context, Clock.fixed(instant, java.time.ZoneOffset.UTC), name)
        try {
            val initial = store.home()
            val now = instant.toEpochMilli()
            val zone = "Asia/Manila"
            val account = Entry(OpenAccount("MariBank", 123456, AccountType.Bank), now - 9 * 86400000L, zone)
            val presets = listOf(
                Preset("coffee", "Coffee", 5000, icon = "coffee"),
                Preset("fare", "Jeepney", 1500, icon = "jeepney"),
                Preset("meal", "Lunch", 9500, icon = "food"),
                Preset("ride", "Tricycle", 2000, icon = "tricycle"),
            )
            val catalog = Catalog(presets = presets, pins = presets.map { it.id } + List(8) { null })
            val earlier = listOf(85200L, 8000, 13200, 6500, 9500, 22000, 15100).flatMapIndexed { index, cents ->
                val start = now - (7 - index) * 86400000L
                listOf(Entry(Start(cents), start, zone), Entry(Purchase(cents, category = "food"), start + 1, zone))
            }
            val entries = listOf(Start(50000), ChangeCatalog(catalog),
                ChangeBill("Electricity", initial.today, 97000), ChangeBill("Internet", initial.today, 59900),
                Purchase(9500, category = "fuel"), Purchase(1500, category = "transport"))
                .mapIndexed { i, action -> Entry(action, now - (5 - i) * 1800000L, zone) }
            store.save(initial.command(add = listOf(account) + earlier + entries))
            val data = WidgetData(store.summary(), store)
            val recent = data.recent("All", null, 2)
            assertEquals(2, recent.size)
            assertSame(recent, data.recent("All", null, 2))
            assertEquals(4, data.recent("All", null, 4).size)
            assertTrue(data.recent("Loans", null, 2).isEmpty())
            assertTrue(data.recent("All", account.id, 2).isEmpty())
            assertSame(data.payments(WidgetOptions()), data.payments(WidgetOptions(mode = "Dark")))
            for (kind in Kind.entries) for (style in listOf("Gasta", "Glass", "Solid", "System")) {
                for (dark in listOf(false, true)) for (format in kind.formats) {
                    val options = WidgetOptions(style = style, accounts = listOf(account.id), amounts = style != "Glass")
                    val w = format.first().digitToInt() * 80
                    val h = format.last().digitToInt() * 76
                    val panel = Panel(context, kind, options, w, h, dark).render(data)
                    assertEquals(format, kind.formats[panel.format])
                    assertTrue(panel.targets.isNotEmpty())
                    val left = (w - panel.w) / 2
                    val top = (h - panel.h) / 2
                    assertTrue(left in 1f..15f && top in 1f..10f)
                    assertEquals(0, panel.bitmap.getPixel(panel.bitmap.width / 2, 0))
                    assertEquals(0, panel.bitmap.getPixel(0, panel.bitmap.height / 2))
                    panel.targets.forEach {
                        assertTrue(it.bounds.left >= left && it.bounds.right <= w - left)
                        assertTrue(it.bounds.top >= top && it.bounds.bottom <= h - top)
                    }
                    assertTrue(panel.bitmap.byteCount <= 2_000_000)
                    if (!options.amounts) assertFalse(panel.targets.any { "₱" in it.description })
                    val other = if (style == "Gasta") Panel(context, kind, options, w, h, !dark).render(data) else null
                    val remote = panel.remote(1, initial.cursor.generation, other)
                    instrumentation.runOnMainSync {
                        val view = remote.apply(context, FrameLayout(context))
                        fun pixels(dp: Int) = (dp * context.resources.displayMetrics.density).toInt()
                        fun exact(dp: Int) = View.MeasureSpec.makeMeasureSpec(pixels(dp), View.MeasureSpec.EXACTLY)
                        view.measure(exact(w), exact(h))
                        view.layout(0, 0, pixels(w), pixels(h))
                        val regions = view.findViewById<FrameLayout>(R.id.widget_targets)
                        assertEquals(panel.targets.size, regions.childCount)
                        panel.targets.forEachIndexed { i, target ->
                            val cell = regions.getChildAt(i)
                            assertTrue(cell.hasOnClickListeners())
                            assertEquals(target.description, cell.contentDescription.toString())
                            assertEquals(pixels(target.bounds.left.toInt()).toDouble(), cell.left.toDouble(), 4.0)
                            assertEquals(pixels(target.bounds.top.toInt()).toDouble(), cell.top.toDouble(), 4.0)
                            assertTrue(cell.width > 0 && cell.height > 0)
                        }
                    }
                    val defaultSize = if (kind == Kind.Recent) kind.formats.first() else kind.formats[1]
                    if (style == "Gasta" && format == defaultSize) {
                        // Inspect the installed layout, including its transparent launcher margin.
                        val file = kind.name + (if (dark) "-night" else "") + ".webp"
                        context.openFileOutput(file, 0).use {
                            assertTrue(panel.bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 94, it))
                        }
                    }
                }
            }
        } finally {
            store.close()
            context.deleteDatabase(name)
        }
        Unit
    }

    @Test fun widgetDefaultsRespectExplicitModesAndTransparency() {
        requireFixtureDevice()
        val default = WidgetOptions(mode = "Default")
        val theme = ThemeOptions(widgetMode = WidgetMode.Dark, dark = Look(accent = Accent.Jade))
        fun render(options: WidgetOptions = default, prefs: ThemeOptions = theme) =
            Panel(context, Kind.Budget, options, 320, 152, false, prefs)
        val inherited = render()
        assertTrue(inherited.dark)
        assertFalse(inherited.automatic)
        assertEquals(0xff91d985.toInt(), inherited.accent)
        assertFalse(render(default.copy(mode = "Light")).dark)
        assertTrue(render(default.copy(mode = "Automatic")).automatic)
        val glass = theme.copy(widgets = WidgetFinish.Glass)
        assertTrue(render(prefs = glass).glass)
        assertFalse(render(default.copy(style = "Solid"), glass).glass)
        assertFalse(render(prefs = glass.copy(opaque = true)).glass)
        assertFalse(render(default.copy(style = "Glass"), theme.copy(contrast = true)).glass)
    }

    @Test fun compactSlotsKeepTheirControls() {
        requireFixtureDevice()
        val options = WidgetOptions()
        val small = Panel(context, Kind.Mascot, options, 60, 60)
        assertEquals(52f, small.w, 0f)
        assertEquals(52f, small.h, 0f)
        val actions = Panel(context, Kind.Actions, options, 130, 60)
        actions.actions()
        assertEquals(2, actions.targets.size)
        assertTrue(actions.targets.all { it.bounds.height() >= 48 && it.bounds.width() >= 48 })
        val budget = Panel(context, Kind.Budget, options, 270, 130)
        assertTrue(budget.h >= 128f)
    }

    @Test fun bindPublishResizeAndRemove() = runBlocking {
        requireFixtureDevice()
        val manager = AppWidgetManager.getInstance(context)
        val host = AppWidgetHost(context, 8039)
        val store = (context as GastaApplication).ledger.get()
        val home = store.home()
        val ids = mutableListOf<Int>()
        try {
            providers.forEach { (provider, kind) ->
                val id = host.allocateAppWidgetId()
                ids += id
                assertTrue(kind.title, manager.bindAppWidgetIdIfAllowed(id, ComponentName(context, provider)))
                assertEquals(kind, context.widgetKind(id))
                val info = manager.getAppWidgetInfo(id)
                assertNotNull(info.configure)
                assertTrue(info.previewLayout != 0 && info.previewImage != 0)
                instrumentation.runOnMainSync {
                    val preview = android.widget.RemoteViews(context.packageName, info.previewLayout)
                        .apply(context, FrameLayout(context)) as android.widget.ImageView
                    val image = requireNotNull(preview.drawable)
                    assertTrue(image.intrinsicWidth > 0 && image.intrinsicHeight > 0)
                    assertEquals(info.targetCellWidth.toDouble() / info.targetCellHeight,
                        image.intrinsicWidth.toDouble() / image.intrinsicHeight, .25)
                }
                val config = WidgetOptions(mode = "Light", generation = home.cursor.generation)
                context.widgets.edit().putString(id.toString(), Json.encodeToString(config)).apply()
                assertEquals(config, context.widgetSettings(id))
            }
            context.publishWidgets()
            ids.forEach { id ->
                manager.updateAppWidgetOptions(id, Bundle().apply {
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 160)
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 152)
                })
            }
            context.publishWidgets()
            assertEquals(home.cursor, store.home().cursor)
        } finally {
            host.deleteHost()
            context.widgets.edit().apply { ids.forEach { remove(it.toString()) } }.apply()
        }
        Unit
    }
}
