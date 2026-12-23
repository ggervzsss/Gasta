package com.ggervzsss.gasta.app

import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.MotionEvent
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import com.ggervzsss.gasta.app.accounts.AccountDeck
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.home.HomeScreen
import com.ggervzsss.gasta.app.launch.FirstFlight
import com.ggervzsss.gasta.ledger.*
import java.time.Instant
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test

/** Sample a real display clock without the Compose test rule's virtual animation clock.
 * These are debug observations. Avoid device-dependent release thresholds. */
class RenderingCostTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun report(message: String) = instrumentation.sendStatus(2, Bundle().apply {
        putString("stream", "\n$message\n")
    })

    private class Samples : Window.OnFrameMetricsAvailableListener {
        private val nanos = mutableListOf<Long>()
        private var late = 0
        private var lost = 0
        private var initial = 0L

        @Synchronized
        override fun onFrameMetricsAvailable(window: Window, metrics: FrameMetrics, dropped: Int) {
            val duration = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            lost += dropped
            if (initial == 0L) initial = duration
            else {
                nanos.add(duration)
                if (duration >= metrics.getMetric(FrameMetrics.DEADLINE)) late++
            }
        }

        @Synchronized
        fun count() = nanos.size

        @Synchronized
        fun finish(label: String): String {
            check(nanos.isNotEmpty()) { "No frame metrics for $label" }
            val sorted = nanos.sorted()
            fun percentile(index: Int) = sorted[(sorted.lastIndex * index) / 100] / 1000000
            val summary = "$label first=${initial / 1000000}ms, frames=${sorted.size}, " +
                "p50=${percentile(50)}ms, p95=${percentile(95)}ms, late=$late, unreported=$lost"
            nanos.clear()
            late = 0
            initial = 0
            lost = 0
            return summary
        }
    }

    @Test fun sampleFlightAndHomeScrollingWithFortyPurchases() {
        requireFixtureDevice()
        val journal = Journal(newId())
        val now = Instant.parse("2027-01-01T10:00:00Z")
        val day = "2027-01-01"
        val start = Entry(Start(50000), now.minusSeconds(600).toEpochMilli(), "Asia/Manila")
        val purchases = List(40) { i ->
            Entry(Purchase(100, category = "food"), now.minusSeconds(40L - i).toEpochMilli(),
                "Asia/Manila", note = "Purchase $i")
        }
        journal.post(Dashboard(journal.cursor, day, emptyList()).command(add = listOf(start) + purchases), now)
        val home = Dashboard(journal.cursor, day, journal.active().reversed().take(40))
        val banks = Institution.entries.take(5).associate { bank ->
            bank.title to Account(bank.title, bank.kind, 10000L, issuer = bank.title)
        }
        val ids = banks.keys.toList()
        var cards by mutableStateOf(false)
        var selected by mutableStateOf(ids.first())
        val changes = AtomicInteger()
        val frames = Samples()
        val thread = HandlerThread("Display samples").apply { start() }
        val ready = CountDownLatch(1)
        val passes = AtomicInteger()
        val app = instrumentation.targetContext.applicationInfo
        val debug = app.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        report("Debuggable=$debug")
        val started = SystemClock.elapsedRealtime()
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                lateinit var host: ComponentActivity
                scenario.onActivity { activity ->
                    host = activity
                    activity.window.addOnFrameMetricsAvailableListener(frames, Handler(thread.looper))
                    activity.setContent {
                        GastaTheme(false, false) {
                            if (cards) Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                AccountDeck(ids, banks, selected, {
                                    if (selected != it) changes.incrementAndGet()
                                    selected = it
                                }, {})
                            } else FirstFlight(true, false) { flying ->
                                SideEffect {
                                    passes.incrementAndGet()
                                    if (!flying) ready.countDown()
                                }
                                HomeScreen(home, false, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
                            }
                        }
                    }
                }
                assertTrue(ready.await(20, TimeUnit.SECONDS))
                val elapsed = SystemClock.elapsedRealtime() - started
                report(frames.finish("Flight"))
                report("Host start through arrival=${elapsed}ms, Home compositions=${passes.get()}, PSS=${Debug.getPss()}KiB")
                // Isolate Home's introductory wave from its first quiet interval at normal speed.
                SystemClock.sleep(2900)
                if (frames.count() > 0) report(frames.finish("Home arrival and wave"))
                SystemClock.sleep(1_000)
                report("Resting Home frames in one second=${frames.count()}")
                fun swipe(forward: Boolean, horizontal: Boolean) {
                    val down = SystemClock.uptimeMillis()
                    for (i in 0..16) {
                        val action = when (i) {
                            0 -> MotionEvent.ACTION_DOWN
                            16 -> MotionEvent.ACTION_UP
                            else -> MotionEvent.ACTION_MOVE
                        }
                        // Do not wait for the queue to become idle in the middle of a gesture.
                        instrumentation.runOnMainSync {
                            val view = host.window.decorView
                            val position = if (forward) .74f - i * .03f else .26f + i * .03f
                            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
                                view.width * (if (horizontal) position else .5f),
                                view.height * (if (horizontal) .46f else position), 0)
                            try { host.dispatchTouchEvent(event) } finally { event.recycle() }
                        }
                        SystemClock.sleep(16)
                    }
                    SystemClock.sleep(450)
                }
                repeat(6) { swipe(it < 3, false) }
                report(frames.finish("Home scroll"))
                report("Home compositions total=${passes.get()}, PSS=${Debug.getPss()}KiB")
                instrumentation.runOnMainSync { cards = true }
                SystemClock.sleep(450)
                repeat(6) { swipe(it < 4, true) }
                instrumentation.runOnMainSync { host.window.removeOnFrameMetricsAvailableListener(frames) }
                report(frames.finish("Card display and swipes"))
                report("Card changes=${changes.get()}, PSS=${Debug.getPss()}KiB")
                assertTrue(changes.get() > 0)
            }
        } finally { thread.quitSafely() }
    }
}
