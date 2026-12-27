package com.ggervzsss.gasta.app

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.widget.*
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.RoomLedger
import java.time.Clock
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class WidgetHostTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext.applicationContext

    @Test fun renderAllSizesAndThemes() = runBlocking {
        requireFixtureDevice()
        val name = "widgets-" + newId() + ".db"
        val store = RoomLedger.open(context, Clock.systemUTC(), name)
        try {
            val initial = store.home()
            val account = Entry(OpenAccount("MariBank", 123456, AccountType.Bank), System.currentTimeMillis(), "UTC")
            val catalog = Catalog(presets = listOf(Preset("coffee", "Coffee", 5000)),
                pins = listOf("coffee") + List(11) { null })
            val entries = listOf(Start(50000), ChangeCatalog(catalog), Purchase(1200, category = "food"),
                ChangeBill("Power", initial.today, 97000)).map { Entry(it, System.currentTimeMillis(), "UTC") }
            store.save(initial.command(add = listOf(account) + entries))
            val data = WidgetData(store.home(), store)
            for (kind in Kind.entries) for (style in listOf("Gasta", "Glass", "System")) {
                for (dark in listOf(false, true)) for (format in kind.formats) {
                    val options = WidgetOptions(style = style, accounts = listOf(account.id), amounts = style != "Glass")
                    val w = format.first().digitToInt() * 80
                    val h = format.last().digitToInt() * 76
                    val panel = Panel(context, kind, options, w, h, dark).render(data)
                    assertTrue(panel.targets.isNotEmpty())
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
                    if (style == "Gasta" && !dark && format == kind.formats.last()) {
                        context.openFileOutput(kind.name + ".png", 0).use { panel.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                }
            }
        } finally {
            store.close()
            context.deleteDatabase(name)
        }
        Unit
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
                assertNotNull(manager.getAppWidgetInfo(id).configure)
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
