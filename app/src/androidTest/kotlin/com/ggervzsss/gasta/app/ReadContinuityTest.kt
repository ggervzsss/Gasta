package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.analytics.ReportScreen
import com.ggervzsss.gasta.ledger.*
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
}
