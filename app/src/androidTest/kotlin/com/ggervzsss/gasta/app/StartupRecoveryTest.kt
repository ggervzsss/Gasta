package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.design.GastaTheme
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.RoomLedger
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class StartupRecoveryTest {
    @get:Rule val ui = createComposeRule()

    @Test fun retryRestartsLiveUpdatesWithoutReplacingTheJournal() {
        requireFixtureDevice()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
        val db = "retry-${newId()}.db"
        val clock = Clock.fixed(Instant.parse("2027-01-01T12:00:00Z"), ZoneId.of("Asia/Manila"))
        try {
            RoomLedger.open(app, clock, db).use { store ->
                val interrupted = object : LedgerStore by store {
                    private val first = AtomicBoolean(true)
                    override suspend fun home(): Dashboard {
                        if (first.getAndSet(false)) throw IOException("Interrupted opening")
                        return store.home()
                    }
                }
                val model = ui.runOnIdle { GastaModel(interrupted, clock, app) }
                try {
                    ui.setContent {
                        val home by model.home.collectAsState()
                        val message by model.errorMessage.collectAsState()
                        GastaTheme(theme == "dark", false) {
                            Surface {
                                val snapshot = home
                                if (snapshot == null) OpeningLedger(message) {
                                    model.errorMessage.value = null
                                    model.resume()
                                } else Text(money(snapshot.position.available))
                            }
                        }
                    }
                    fun await(label: String) = ui.waitUntil(15000) {
                        ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
                    }
                    await("Try again")
                    ui.onRoot().captureFixture("retry-$theme")
                    ui.onNodeWithText("Try again").performClick()
                    await("₱0.00")
                    // Write outside the model so only the restored observer can deliver the change.
                    runBlocking {
                        val before = store.home()
                        assertEquals(0L, before.cursor.revision)
                        store.save(before.command(add = listOf(model.entry(Start(12345)))))
                    }
                    await("₱123.45")
                    assertEquals(1L, model.home.value?.cursor?.revision)
                } finally { model.viewModelScope.cancel() }
            }
        } finally { app.deleteDatabase(db) }
    }
}
