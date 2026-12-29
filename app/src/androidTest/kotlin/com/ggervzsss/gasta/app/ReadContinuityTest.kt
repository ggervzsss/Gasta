package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.analytics.ReportScreen
import com.ggervzsss.gasta.app.history.HistoryScreen
import com.ggervzsss.gasta.ledger.*
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Test

/** Hold a real read open so even a single loading frame becomes observable. */
class ReadContinuityTest : LedgerScreenFixture() {
    private val dark = InstrumentationRegistry.getArguments().getString("theme") == "dark"

    @Composable
    private fun reading(wrap: () -> LedgerStore): GastaModel {
        val reader = remember { GastaModel(wrap(), clock, context) }
        DisposableEffect(reader) { onDispose { reader.viewModelScope.cancel() } }
        return reader
    }

    @Test fun peopleKeepsThePreviousTabUntilReadyAndReusesTheResult() {
        val gate = CompletableDeferred<Unit>()
        val reads = AtomicInteger()
        show(Purchase(2000, treated = listOf(PersonAmount("Sam", 2000))), dark = dark) { home, _ ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun people(period: Period): List<PeopleEvent> {
                        reads.incrementAndGet()
                        gate.await()
                        return store.people(period)
                    }
                }
            }
            Surface { ReportScreen(home, reader, {}) {} }
        }
        node(hasText("My spending"))
        tap("Cash flow", true)
        node(hasText("Net cash flow"))
        tap("People", true)
        ui.waitUntil(5000) { reads.get() == 1 }
        ui.onNodeWithText("Cash flow").assertIsSelected()
        ui.onNodeWithText("Net cash flow").assertIsDisplayed()
        ui.onNodeWithText("Finding shared expenses").assertDoesNotExist()
        tap("Spending", true)
        gate.complete(Unit)
        ui.onNodeWithText("Spending").assertIsSelected()
        tap("People", true)
        node(hasText("By person")).assertIsDisplayed()
        tap("Cash flow", true)
        tap("People", true)
        node(hasText("By person")).assertIsDisplayed()
        assertEquals(2, reads.get())
    }

    @Test fun pendingMonthKeepsTheLabelAndAmountsTogetherAndAcceptsAnotherStep() {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        show(Purchase(8500), dark = dark) { home, _ ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun report(period: Period): Report {
                        if (period == Period("2026-12-01", "2026-12-31")) {
                            started.complete(Unit)
                            gate.await()
                        }
                        return store.report(period)
                    }
                }
            }
            Surface { ReportScreen(home, reader, {}) {} }
        }
        node(hasText("My spending"))
        node(hasContentDescription("Previous period")).performClick()
        ui.waitUntil(5000) { started.isCompleted }
        ui.onNodeWithText("January 2027").assertIsDisplayed()
        ui.onAllNodesWithText("₱85.00")[0].assertIsDisplayed()
        ui.onNodeWithText("December 2026").assertDoesNotExist()
        node(hasContentDescription("Previous period")).performClick()
        gate.complete(Unit)
        node(hasText("November 2026")).assertIsDisplayed()
        ui.onNodeWithText("₱85.00").assertDoesNotExist()
    }

    @Test fun keepTheDateAndRowsTogetherAndHonorRapidWeekChanges() {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        show(Purchase(8500), dark = dark) { home, _ ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun read(period: Period, limit: Int, offset: Int): List<Posted> {
                        if (period.from == "2026-12-25") {
                            started.complete(Unit)
                            gate.await()
                        }
                        return store.read(period, limit, offset)
                    }
                }
            }
            Surface { HistoryScreen(home, reader, {}, {}, null, {}) }
        }
        node(hasText("₱415.00")).assertIsDisplayed()
        node(hasContentDescription("Previous week")).performClick()
        ui.waitUntil(5000) { started.isCompleted }
        ui.onNodeWithText("Today · Jan 1").assertIsDisplayed()
        ui.onNodeWithText("₱415.00").assertIsDisplayed()
        ui.onNodeWithText("Loading activity").assertDoesNotExist()
        ui.onNodeWithContentDescription("Add entry").assertIsNotEnabled()
        node(hasContentDescription("Previous week")).performClick()
        node(hasText("Friday · Dec 18, 2026")).assertIsDisplayed()
        gate.complete(Unit)
        node(hasText("No entries this day")).assertIsDisplayed()
        ui.onNodeWithText("₱415.00").assertDoesNotExist()
        tap("Today", true)
        node(hasText("₱415.00")).assertIsDisplayed()
    }

    @Test fun failedDayReadCanBeDismissedOrRetried() {
        val attempts = AtomicInteger()
        show(Purchase(8500), dark = dark) { home, _ ->
            val reader = reading {
                object : LedgerStore by store {
                    override suspend fun read(period: Period, limit: Int, offset: Int): List<Posted> {
                        if (period.from == "2026-12-25" && attempts.incrementAndGet() <= 2) throw IOException()
                        return store.read(period, limit, offset)
                    }
                }
            }
            Surface { HistoryScreen(home, reader, {}, {}, null, {}) }
        }
        node(hasText("₱415.00"))
        node(hasContentDescription("Previous week")).performClick()
        tap("Close", true)
        node(hasContentDescription("Add entry")).assertIsEnabled()
        ui.onNodeWithText("Today · Jan 1").assertIsDisplayed()
        node(hasContentDescription("Previous week")).performClick()
        tap("Try again", true)
        node(hasText("Friday · Dec 25, 2026")).assertIsDisplayed()
        node(hasText("No entries this day")).assertIsDisplayed()
    }
}
