package com.ggervzsss.gasta.app

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.RoomLedger
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith

/** Real panels, real Room and one disposable database per test. */
@RunWith(AndroidJUnit4::class)
abstract class LedgerScreenFixture {
    companion object {
        @JvmStatic @BeforeClass fun requireIsolatedFixture() = requireFixtureDevice()
    }

    @get:Rule val ui = createComposeRule()
    protected val context get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    protected val clock = Clock.fixed(Instant.parse("2027-01-01T12:00:00Z"), ZoneId.of("Asia/Manila"))
    protected val db = "screens-" + newId() + ".db"
    protected lateinit var store: RoomLedger
    protected lateinit var model: GastaModel
    protected fun entry(a: Action) = Entry(a, clock.millis(), clock.zone.id)
    protected val wallet = entry(OpenAccount("Wallet", 100000))
    protected val day = Period("2027-01-01", "2027-01-01")

    protected fun show(vararg extra: Action, dark: Boolean = false, earlier: List<Entry> = emptyList(),
        openBudget: Boolean = true,
        content: @Composable (Dashboard, Boolean) -> Unit) {
        assertEquals(expectedTestTarget(), context.packageName)
        store = RoomLedger.open(context, clock, db)
        runBlocking {
            store.save(store.home().command(add = earlier + listOfNotNull(wallet, if (openBudget) entry(Start(50000)) else null) + extra.map(::entry)))
        }
        model = ui.runOnIdle { GastaModel(store, clock, context) }
        ui.setContent {
            val home by model.home.collectAsState()
            val busy by model.busy.collectAsState()
            GastaTheme(dark, false) { home?.let { content(it, busy) } }
        }
    }

    @After fun close() {
        if (::model.isInitialized) ui.runOnIdle { model.viewModelScope.cancel() }
        if (::store.isInitialized) {
            store.close()
            context.deleteDatabase(db)
        }
    }

    /** A sheet owns a different window from the host activity. On some phones
     * the accessibility root stays null even when the sheet has input focus. */
    protected fun pressFixtureBack() {
        requireFixtureDevice()
        val runner = InstrumentationRegistry.getInstrumentation()
        ui.waitUntil(5000) {
            var focused = false
            runner.runOnMainSync {
                focused = android.view.inspector.WindowInspector.getGlobalWindowViews().any {
                    it.context.packageName == expectedTestTarget() && it.isAttachedToWindow && it.hasWindowFocus()
                }
            }
            focused
        }
        runner.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
    }

    protected fun node(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        ui.waitUntil(30000) {
            assertNull(model.errorMessage.value)
            ui.onAllNodes(matcher).fetchSemanticsNodes(atLeastOneRootRequired = false).size == 1
        }
        return ui.onNode(matcher)
    }
    protected fun tap(label: String, fixed: Boolean = false) {
        val button = node(hasText(label) and hasClickAction())
        if (fixed) button.assertIsDisplayed() else button.performScrollTo()
        button.performClick()
    }
    protected fun field(label: String, value: String) =
        node(hasSetTextAction() and (hasContentDescription(label) or hasText(label))).performScrollTo().performTextReplacement(value)
    protected fun save(label: String, fixed: Boolean = false): Position {
        val before = requireNotNull(model.home.value).cursor.revision
        tap(label, fixed)
        ui.waitUntil(30000) {
            assertNull(model.errorMessage.value)
            !model.busy.value && model.home.value?.cursor?.revision == before + 1
        }
        ui.waitForIdle()
        return runBlocking { store.home().position }
    }
}
