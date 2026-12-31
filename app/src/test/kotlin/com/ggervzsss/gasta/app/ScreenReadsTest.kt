package com.ggervzsss.gasta.app

import com.ggervzsss.gasta.ledger.Cursor
import com.ggervzsss.gasta.ledger.Dashboard
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class ScreenReadsTest {
    private val home = Dashboard(Cursor("original"), "2027-01-01", emptyList())

    @Test fun openingIsConsumedOnceAndMemoryIsBounded() = runBlocking {
        val count = AtomicInteger()
        val reader = ScreenReads<String, Int>(this, 2) { _, _ -> count.incrementAndGet() }
        reader.reset(home)
        reader.prepare(home, "a")
        reader.prepare(home, "a")
        assertEquals(1, reader.read(home, "a"))
        assertEquals(1, reader.read(home, "a"))
        reader.read(home, "b")
        reader.read(home, "c")
        assertNull(reader.cached(home, "a"))
        assertEquals(3, count.get())
    }

    @Test fun rolloverEditAndRestoreCannotReuseResults() = runBlocking {
        val reader = ScreenReads<String, String>(this, 1) { h, _ -> h.today }
        reader.reset(home)
        reader.read(home, "a")
        for (other in listOf(
            home.copy(today = "2027-01-02"),
            home.copy(cursor = home.cursor.copy(revision = 1)),
            home.copy(cursor = Cursor("restored")),
        )) assertNull(reader.cached(other, "a"))
        reader.reset(home.copy())
        assertNull(reader.cached(home, "a"))
    }

    @Test fun lateResultCannotRepopulateAfterReplacement() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val began = CompletableDeferred<Unit>()
        val reader = ScreenReads<String, String>(this, 1) { h, _ ->
            began.complete(Unit)
            gate.await()
            h.cursor.generation
        }
        val next = home.copy(cursor = Cursor("replacement"))
        reader.reset(home)
        val old = async { reader.read(home, "a") }
        began.await()
        reader.reset(next)
        gate.complete(Unit)
        old.await()
        assertNull(reader.cached(next, "a"))
        assertEquals("replacement", reader.read(next, "a"))
    }

    @Test fun failedPreparationAllowsRetry() = runBlocking {
        supervisorScope {
            val count = AtomicInteger()
            val reader = ScreenReads<String, Int>(this, 1) { _, _ ->
                if (count.incrementAndGet() == 1) throw IOException()
                42
            }
            reader.reset(home)
            reader.prepare(home, "a")
            try {
                reader.read(home, "a")
                fail("Expected the original read failure")
            } catch (_: IOException) {
                assertNull(reader.cached(home, "a"))
            }
            assertEquals(42, reader.read(home, "a"))
        }
    }
}
