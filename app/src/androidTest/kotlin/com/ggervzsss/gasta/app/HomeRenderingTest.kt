package com.ggervzsss.gasta.app

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.home.HomeScreen
import com.ggervzsss.gasta.app.launch.FirstFlight
import com.ggervzsss.gasta.ledger.*
import java.io.File
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import org.junit.Rule
import org.junit.Test

/** Optional evidence only in the isolated test install. All content comes from a synthetic Journal. */
internal fun SemanticsNodeInteraction.captureFixture(name: String) {
    if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return
    requireFixtureDevice()
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val dir = File(context.cacheDir, "design-checks").apply { mkdirs() }
    val bitmap = captureToImage(timeoutMillis = 30_000).asAndroidBitmap()
    File(dir, "$name.png").outputStream().buffered().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
}

class HomeRenderingTest {
    @get:Rule val ui = createComposeRule(ComposeUiTestConfig(testTimeout = 5.minutes))

    private fun activity(): Dashboard {
        val journal = Journal(newId())
        val now = Instant.parse("2027-01-01T10:00:00Z")
        val day = "2027-01-01"
        fun entry(action: Action, minutes: Long, note: String = "") =
            Entry(action, now.minusSeconds(minutes * 60).toEpochMilli(), "Asia/Manila", note = note)
        journal.post(Dashboard(journal.cursor, day, emptyList()).command(add = listOf(
            entry(Start(50_000), 600),
            entry(External(CASH, 4_000, FlowKind.Decrease), 558),
            entry(Purchase(9_000, category = "coffee"), 465, "Coffee"),
            entry(Purchase(12_000, category = "food"), 292, "Lunch"),
            entry(Purchase(8_500, category = "transport"), 153, "Transport"),
        )), now)
        return Dashboard(journal.cursor, day, journal.active().reversed())
    }

    @Test fun homeAndMenuInBothThemes() {
        val active = activity()
        val empty = Dashboard(Cursor(newId()), active.today, emptyList())
        var populated by mutableStateOf(false)
        var dark by mutableStateOf(false)
        ui.setContent {
            var menu by remember { mutableStateOf(false) }
            var masked by remember { mutableStateOf(false) }
            GastaTheme(dark, false) {
                HomeScreen(if (populated) active else empty, masked, onMask = { masked = !masked },
                    onSettings = {}, onSetup = {}, onAccounts = {}, onRollover = {}, onAdd = {},
                    onDecrease = {}, onTransfer = {}, onHistory = {}, onReceipt = {}, onBudget = {},
                    onEntry = {}, onMenu = { menu = true }, menuOpen = menu, onDismissMenu = { menu = false })
            }
        }
        for (mode in listOf("light", "dark")) {
            ui.runOnIdle { dark = mode == "dark"; populated = false }
            ui.onNodeWithText("Set budget").assertIsDisplayed()
            ui.onRoot().captureFixture("home-empty-$mode")
            ui.runOnIdle { populated = true }
            ui.onNodeWithText("₱165.00").assertIsDisplayed()
            ui.onRoot().captureFixture("home-$mode")
            ui.onNodeWithContentDescription("App Menu").performClick()
            ui.onNodeWithText("Money Notes").assertIsDisplayed()
            ui.onRoot().captureFixture("menu-$mode")
            ui.onNodeWithContentDescription("Close App Menu").performClick()
            ui.onNodeWithContentDescription("Hide amounts").performClick()
            ui.onAllNodesWithText("₱", substring = true, useUnmergedTree = true).assertCountEquals(0)
            ui.onRoot().captureFixture("hidden-$mode")
            ui.onNodeWithContentDescription("Show amounts").performClick()
        }
    }

    @Test fun walletReachesBothDestinations() {
        val active = activity()
        val empty = Dashboard(Cursor(newId()), active.today, emptyList())
        ui.mainClock.autoAdvance = false
        var populated by mutableStateOf(false)
        var dark by mutableStateOf(false)
        ui.setContent {
            key(populated, dark) {
                GastaTheme(dark, false) {
                    FirstFlight(cold = true, interrupted = false) {
                        HomeScreen(if (populated) active else empty, false, onMask = {},
                            onSettings = {}, onSetup = {}, onAccounts = {}, onRollover = {}, onAdd = {},
                            onDecrease = {}, onTransfer = {}, onHistory = {}, onReceipt = {}, onBudget = {},
                            onEntry = {}, onMenu = {})
                    }
                }
            }
        }
        for (mode in listOf("light", "dark")) for (target in listOf("empty", "populated")) {
            ui.runOnUiThread { populated = target == "populated"; dark = mode == "dark" }
            ui.mainClock.advanceTimeBy(1000)
            if (!populated) ui.onRoot().captureFixture("flight-$mode")
            ui.mainClock.advanceTimeBy(840)
            ui.onRoot().captureFixture("delivery-$target-$mode")
            ui.mainClock.advanceTimeBy(620)
            ui.onNodeWithText(if (populated) "₱165.00" else "Set budget").assertIsDisplayed()
        }
    }
}
