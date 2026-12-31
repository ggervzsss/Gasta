package com.ggervzsss.gasta.app

import android.graphics.Bitmap
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.budget.BudgetForm
import com.ggervzsss.gasta.app.design.BirdRoutine
import com.ggervzsss.gasta.app.design.GastaSize
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.app.design.HomeMotion
import com.ggervzsss.gasta.app.design.rememberHomeMotion
import com.ggervzsss.gasta.app.design.Panel
import com.ggervzsss.gasta.app.settings.*
import com.ggervzsss.gasta.app.design.HomeControls
import com.ggervzsss.gasta.app.design.LocalEntryMotion
import com.ggervzsss.gasta.app.home.HomeHeader
import com.ggervzsss.gasta.app.home.HomeScreen
import com.ggervzsss.gasta.app.launch.FirstFlight
import com.ggervzsss.gasta.ledger.*
import java.io.File
import java.time.Instant
import kotlin.random.Random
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

    @Test fun distinguishZeroOpeningFromAnExhaustedDay() {
        val now = Instant.parse("2027-01-01T10:00:00Z")
        val day = budgetDay(now).toString()
        fun snapshot(vararg actions: Action): Dashboard {
            val book = Journal(newId())
            val events = actions.map { Entry(it, now.toEpochMilli(), "Asia/Manila") }
            book.post(Dashboard(book.cursor, day, emptyList()).command(add = events), now)
            return Dashboard(book.cursor, day, book.active().reversed())
        }
        var home by mutableStateOf(snapshot(Start(0)))
        var masked by mutableStateOf(false)
        var opened = false
        ui.setContent {
            GastaTheme(false, false) {
                HomeScreen(home, masked, { masked = !masked }, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
                    onReserves = { opened = true })
            }
        }
        ui.onNodeWithText("You started at ₱0.", substring = true).assertIsDisplayed()
        ui.onRoot().captureFixture("zero-opening-light")
        ui.runOnIdle { home = snapshot(Start(5000), Purchase(5000, category = "food")) }
        ui.onNodeWithText("You’ve used today’s budget.").assertIsDisplayed()
        ui.onRoot().captureFixture("spent-all-light")
        ui.runOnIdle { home = snapshot(Start(5000), Hold("Lunch", 5000)) }
        ui.onNodeWithText("₱50.00 set aside").assertIsDisplayed()
        ui.onNodeWithText("You’ve used today’s budget.").assertDoesNotExist()
        ui.onRoot().captureFixture("all-reserved-light")
        ui.onNodeWithContentDescription("Hide budget amounts").performClick()
        ui.onNodeWithText("₱50.00 set aside").assertDoesNotExist()
        ui.onNodeWithText("•••• set aside").performClick()
        ui.runOnIdle { check(opened) }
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
                    onSettings = {}, budgetForm = { BudgetForm(empty, false, {}) }, onAccounts = {}, onAdd = {},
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
            ui.onNodeWithContentDescription("Hide budget amounts").performClick()
            ui.onNodeWithText("₱165.00", useUnmergedTree = true).assertDoesNotExist()
            ui.onNodeWithText("−₱85.00").assertIsDisplayed()
            ui.onRoot().captureFixture("hidden-$mode")
            ui.onNodeWithContentDescription("Show budget amounts").performClick()
        }
    }

    @Test fun flowAndGreetingKeepTheWordmarkAndControlsInPlace() {
        val home = activity()
        val captureFrames = InstrumentationRegistry.getArguments().getString("motionFrames") == "true"
        var dark by mutableStateOf(false)
        var entries = 0
        var visible by mutableStateOf(false)
        ui.mainClock.autoAdvance = false
        ui.setContent {
            key(dark) {
                GastaTheme(dark, false) {
                    HomeScreen(home, false, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, { entries++ }, {},
                        motion = rememberHomeMotion(enabled = visible))
                }
            }
        }
        for (mode in listOf("light", "dark")) {
            ui.runOnUiThread { dark = mode == "dark"; visible = false }
            ui.mainClock.advanceTimeBy(64)
            ui.onNodeWithContentDescription("Greet Gasta mascot").assertDoesNotExist()
            val title = ui.onNodeWithText("Gasta").assertIsDisplayed()
            val bounds = title.fetchSemanticsNode().boundsInRoot
            val resting = title.captureToImage().asAndroidBitmap()
            ui.runOnUiThread { visible = true }
            ui.mainClock.advanceTimeBy(48)
            val greet = ui.onNodeWithContentDescription("Greet Gasta mascot")
            greet.assertHasClickAction().assertIsDisplayed()
            val fab = ui.onNodeWithContentDescription("Manual Expense").assertHasClickAction()
            val origin = fab.fetchSemanticsNode().boundsInRoot
            var secondCycle: Bitmap? = null
            for (frame in 0..134) {
                if (frame == 87) greet.performClick()
                ui.mainClock.advanceTimeBy(32)
                if (captureFrames || frame in listOf(19, 30, 81, 98)) {
                    ui.onRoot().captureFixture("identity-$mode-${frame.toString().padStart(3, '0')}")
                }
                if (frame == 30) check(!resting.sameAs(title.captureToImage().asAndroidBitmap()))
                if (frame == 81) secondCycle = title.captureToImage().asAndroidBitmap()
                if (frame == 98) {
                    val afterGreeting = title.captureToImage().asAndroidBitmap()
                    check(!resting.sameAs(afterGreeting))
                    check(!checkNotNull(secondCycle).sameAs(afterGreeting))
                }
                if (frame in listOf(30, 81, 98)) {
                    check(title.fetchSemanticsNode().boundsInRoot == bounds)
                    check(fab.fetchSemanticsNode().boundsInRoot == origin)
                    check(entries == 0)
                }
            }
        }
        ui.onNodeWithContentDescription("Manual Expense").performClick()
        ui.runOnIdle { check(entries == 1) }
    }

    @Test fun classicGlowMovesAcrossTheDockWithoutMovingTheControls() {
        val mode = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
        val motion = HomeMotion()
        var expanded by mutableStateOf(false)
        var theme by mutableStateOf(ThemeOptions(light = Look().preset(Style.Classic)))
        ui.setContent {
            ApplyPreferences(Appearance(theme = theme)) {
                GastaTheme(mode == "dark", false) {
                    CompositionLocalProvider(LocalEntryMotion provides motion.takeIf { expanded }) {
                        Surface(Modifier.padding(20.dp)) {
                            HomeControls({}, {}, {}, motion = motion, expanded = expanded)
                        }
                    }
                }
            }
        }
        fun frame() = ui.onRoot().captureToImage().asAndroidBitmap()
        val button = ui.onNodeWithContentDescription("Manual Expense")
        val bounds = button.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val rest = frame()
        ui.runOnIdle { motion.advance(500.0) }
        check(!rest.sameAs(frame()))
        check(button.fetchSemanticsNode().boundsInRoot == bounds)
        ui.onRoot().captureFixture("classic-glow-$mode")
        ui.runOnIdle { expanded = true }
        ui.onNodeWithContentDescription("Close expense entry").assertIsDisplayed()
        val start = frame()
        ui.runOnIdle { motion.advance(550.0) }
        check(!start.sameAs(frame()))
        ui.onRoot().captureFixture("classic-flow-$mode")
        ui.runOnIdle { theme = theme.copy(reduced = true) }
        val still = frame()
        ui.runOnIdle { motion.advance(750.0) }
        check(still.sameAs(frame()))
        check(!motion.entryDockVisible)
    }

    @Test fun scrollingTheHeaderAwayLeavesTheDockStillAndPausesIdleFrames() {
        val sample = activity()
        val purchase = sample.recent.first()
        val home = sample.copy(recent = List(48) { purchase.copy(entry = purchase.entry.copy(id = newId())) })
        lateinit var motion: HomeMotion
        ui.mainClock.autoAdvance = false
        ui.setContent {
            GastaTheme(true, false) {
                motion = checkNotNull(rememberHomeMotion())
                HomeScreen(home, false, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, motion = motion)
            }
        }
        ui.mainClock.advanceTimeBy(96)
        ui.onNode(hasScrollToIndexAction()).performScrollToIndex(24)
        ui.mainClock.advanceTimeBy(128)
        ui.onNodeWithText("Gasta").assertDoesNotExist()
        val fab = ui.onNodeWithContentDescription("Manual Expense").assertIsDisplayed()
        val bounds = fab.fetchSemanticsNode().boundsInRoot
        val initial = fab.captureToImage().asAndroidBitmap()
        ui.mainClock.advanceTimeBy(320)
        check(initial.sameAs(fab.captureToImage().asAndroidBitmap()))
        ui.mainClock.advanceTimeBy(3000)
        check(!motion.active)
        val phase = motion.phaseMillis
        check(bounds == fab.fetchSemanticsNode().boundsInRoot)
        ui.onRoot().captureFixture("long-list-rest")
        ui.mainClock.advanceTimeBy(1600)
        check(phase == motion.phaseMillis)
        check(initial.sameAs(fab.captureToImage().asAndroidBitmap()))
        ui.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        // The visibility callback runs at layout, after the scroll request.
        ui.waitForIdle()
        ui.onNodeWithText("Gasta").assertIsDisplayed()
        check(motion.header.visible)
        ui.mainClock.advanceTimeUntil(500) { phase != motion.phaseMillis }
    }

    @Test fun headerKeepsTheMovingTargetBetweenLogoAndSettings() {
        val motion = HomeMotion(BirdRoutine(Random(12)))
        var settings = 0
        ui.setContent {
            GastaTheme(false, false) {
                Surface(Modifier.padding(horizontal = GastaSize.gutter)) {
                    HomeHeader({ settings++ }, motion)
                }
            }
        }
        val bird = ui.onNodeWithContentDescription("Greet Gasta mascot")
        val home = bird.fetchSemanticsNode().boundsInRoot
        val gear = ui.onNodeWithContentDescription("Settings").fetchSemanticsNode().boundsInRoot
        val title = ui.onNodeWithText("Gasta").fetchSemanticsNode().boundsInRoot
        fun advanceUntil(condition: () -> Boolean) = ui.runOnIdle {
            repeat(4000) {
                motion.advance(32.0)
                if (condition()) return@runOnIdle
            }
            error("Expected position was never reached")
        }
        advanceUntil { motion.bird.step > .8f && motion.bird.travel > .1f }
        ui.onRoot().captureFixture("header-walk")
        advanceUntil { motion.bird.travel == 1f && motion.bird.lift == 0f }
        ui.onRoot().captureFixture("header-walk-turn")
        val far = bird.fetchSemanticsNode().boundsInRoot
        check(far.right <= gear.left && gear.left - far.right < home.width / 3) { "Bird $far, settings $gear" }
        advanceUntil { motion.bird.reverse == 1f && motion.bird.step < -.8f }
        ui.onRoot().captureFixture("header-walk-home")
        advanceUntil { motion.bird.travel > .98f && motion.bird.lift > 40f }
        val airborne = bird.fetchSemanticsNode().boundsInRoot
        check(airborne.left > home.left && airborne.right <= gear.left && home.left >= title.right)
        ui.onRoot().captureFixture("header-flight")
        bird.performTouchInput { click() }
        ui.runOnIdle { motion.advance(370.0) }
        check(motion.bird.chirp > .95f && motion.bird.travel > 0f)
        advanceUntil { motion.bird.reverse == 1f && motion.bird.lift > 40f && motion.bird.travel < .85f }
        ui.onRoot().captureFixture("header-flight-home")
        advanceUntil { motion.bird.brake > .99f }
        ui.onRoot().captureFixture("header-brake")
        advanceUntil { motion.bird.crouch > .8f }
        check(bird.fetchSemanticsNode().boundsInRoot == home && settings == 0)
        ui.onRoot().captureFixture("header-landing")
        advanceUntil { motion.bird.tuck > .98f }
        ui.onRoot().captureFixture("header-preen")
    }

    @Test fun homeKeepsAnimatingUnderTheMenuAndSheet() {
        val home = activity()
        var menu by mutableStateOf(false)
        var sheet by mutableStateOf(false)
        ui.mainClock.autoAdvance = false
        ui.setContent {
            GastaTheme(false, false) {
                HomeScreen(home, false, {}, {}, {}, {}, { sheet = true }, {}, {}, {}, {}, {}, {},
                    { menu = true }, menuOpen = menu, onDismissMenu = { menu = false })
                if (sheet) Panel("Test sheet", { sheet = false }) { androidx.compose.material3.Text("Visible header") }
            }
        }
        fun advance(ms: Long) {
            ui.mainClock.advanceTimeBy(ms)
            ui.waitForIdle()
        }
        advance(96)
        // Android's touch ripple runs independently of the Compose clock.
        ui.onNodeWithContentDescription("App Menu").performSemanticsAction(SemanticsActions.OnClick)
        advance(560)
        ui.onNodeWithText("Money Notes").assertIsDisplayed()
        fun screen() = ui.onRoot().captureToImage().asAndroidBitmap()
        val first = screen()
        ui.onRoot().captureFixture("menu-a")
        advance(850)
        val second = screen()
        ui.onRoot().captureFixture("menu-b")
        fun strip(frame: Bitmap, y: Int) = Bitmap.createBitmap(frame, 0, y, frame.width, frame.height / 6)
        check(!strip(first, 0).sameAs(strip(second, 0)))
        val bottom = first.height * 5 / 6
        check(strip(first, bottom).sameAs(strip(second, bottom)))
        ui.onNodeWithContentDescription("Close App Menu").performClick()
        advance(400)
        // The dialog attaches in a new window. Wait for its first layout before
        // advancing the entrance, which needs the measured height of that window.
        ui.onNodeWithText("Add").performClick()
        ui.waitUntil(10_000) {
            advance(64)
            runCatching { ui.onNodeWithText("Visible header").assertIsDisplayed() }.isSuccess
        }
        advance(650)
        ui.onNodeWithText("Visible header").assertIsDisplayed()
        val logo = ui.onNodeWithText("Gasta")
        val before = logo.captureToImage().asAndroidBitmap()
        captureFixtureWindow("sheet-a")
        advance(780)
        check(!before.sameAs(logo.captureToImage().asAndroidBitmap()))
        captureFixtureWindow("sheet-b")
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
                            onSettings = {}, budgetForm = { BudgetForm(empty, false, {}) }, onAccounts = {}, onAdd = {},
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

/** Android 13 can return just the base activity when Compose captures a
 * bottom sheet. Only sample the display during a dedicated fixture test.
 * Discard the frame if another window gains focus during capture. */
internal fun captureFixtureWindow(name: String) {
    if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return
    requireFixtureDevice()
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val context = instrumentation.targetContext
    check(context.packageName == "com.ggervzsss.gasta.app.verification")
    val automation = instrumentation.uiAutomation
    automation.waitForIdle(180, 5000)
    fun checkWindow() {
        check(automation.rootInActiveWindow?.packageName?.toString() == context.packageName) {
            "Another app is in front of the test window."
        }
    }
    checkWindow()
    val screenshot = requireNotNull(automation.takeScreenshot())
    try {
        checkWindow()
        val dir = File(context.cacheDir, "design-checks").apply { mkdirs() }
        File(dir, "$name.png").outputStream().buffered().use {
            check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    } finally {
        screenshot.recycle()
    }
}
