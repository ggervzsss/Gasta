package com.ggervzsss.gasta.app.recovery

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BackupAttemptTest {
    private var clock = 20L
    private var attempt = 0L
    private var verified = 10L
    private var error: String? = null
    private var checks = 0

    private fun run(index: Int, operation: () -> Unit) = runBlocking {
        runBackup(index, { clock++ }, { attempt = it }, { checks++; operation() },
            { verified = it; error = null }, { error = it })
    }

    @Test fun v13v20PermissionLossAndMissedDeliveryPreserveLastGoodStatus() {
        assertEquals(Delivery.Retry,run(0) { throw SecurityException("private document id") })
        assertEquals(20,attempt)
        assertEquals(10,verified)
        assertTrue(error!!.contains("Choose the folder"))
        assertFalse(error!!.contains("private"))
        assertEquals(Delivery.Failed,run(1) { throw IOException("unreadable") })
        assertEquals(21,attempt)
        assertEquals(10,verified)
        assertEquals(2,checks)
        assertEquals(Delivery.Success,run(0) {})
        assertNull(error)
        assertEquals(22,attempt)
        assertEquals(23,verified)
    }

    @Test fun v13CancellationDoesNotReportSuccessOrTriggerAnotherAttempt() {
        assertThrows(CancellationException::class.java) { run(0) { throw CancellationException() } }
        assertEquals(1,checks)
        assertEquals(20,attempt)
        assertEquals(10,verified)
        assertNull(error)
    }
}
