package com.ggervzsss.gasta.app

import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.RoomLedger
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SaveRecoveryTest {
    @Test fun rejectDoubleSubmitAndDistinguishFailedWritesFromLostResponses() = runBlocking {
        requireFixtureDevice()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val db = "saves-${newId()}.db"
        val clock = Clock.fixed(Instant.parse("2027-01-01T12:00:00Z"), ZoneId.of("Asia/Manila"))
        val gate = CompletableDeferred<Unit>()
        val count = AtomicInteger()
        val saved = AtomicInteger()
        try {
            RoomLedger.open(app, clock, db).use { store ->
                val loads = AtomicInteger()
                val interrupted = object : LedgerStore by store {
                    override suspend fun home(): Dashboard {
                        loads.incrementAndGet()
                        return store.home()
                    }

                    override suspend fun save(command: Command) {
                        gate.await()
                        if (count.incrementAndGet() == 1) throw IOException("Interrupted before write")
                        store.save(command)
                        throw IOException("Lost response after commit")
                    }
                }
                val model = withContext(Dispatchers.Main) { GastaModel(interrupted, clock, app) }
                try {
                    val home = withTimeout(15000) { model.home.first { it != null }!! }
                    val notices = mutableListOf<String>()
                    model.viewModelScope.launch(Dispatchers.Main.immediate) {
                        model.notices.collect { notices.add(it.message) }
                    }
                    val cmd = home.command(add = listOf(model.entry(Start(10000))))
                    fun submit() = model.submit(cmd) { saved.incrementAndGet() }
                    withContext(Dispatchers.Main) {
                        submit()
                        submit()
                        assertTrue(model.busy.value)
                        gate.complete(Unit)
                    }
                    suspend fun waitForSave() = withTimeout(15000) { model.busy.first { !it } }
                    waitForSave()
                    assertNotNull(model.errorMessage.value)
                    assertEquals(1, count.get())
                    assertEquals(0, saved.get())
                    withContext(Dispatchers.Main) { assertTrue(notices.isEmpty()) }
                    assertEquals(home.cursor, store.home().cursor)
                    model.dismissError()
                    withContext(Dispatchers.Main) { submit() }
                    waitForSave()
                    assertNull(model.errorMessage.value)
                    assertEquals(1, saved.get())
                    withContext(Dispatchers.Main) { assertEquals(listOf("Budget started"), notices) }
                    assertTrue(store.confirmed(cmd))
                    withContext(Dispatchers.Main) { model.resume() }.join()
                    assertEquals(2, loads.get())
                    assertFalse(store.current(home))
                    val snapshot = store.summary()
                    assertTrue(snapshot.recent.isEmpty())
                    assertTrue(store.current(snapshot))
                    assertFalse(store.current(snapshot.copy(today = "2026-12-31")))
                    assertFalse(store.current(snapshot.copy(cursor = snapshot.cursor.copy(generation = newId()))))
                    assertFalse(store.confirmed(cmd.copy(add = listOf(model.entry(Start(20000))))))
                    assertEquals(1L, store.home().cursor.revision)
                } finally { model.viewModelScope.cancel() }
            }
            RoomLedger.open(app, clock, db).use { store ->
                assertEquals(10000L, store.home().position.available)
                assertEquals(1L, store.home().cursor.revision)
            }
        } finally {
            app.deleteDatabase(db)
        }
    }
}
