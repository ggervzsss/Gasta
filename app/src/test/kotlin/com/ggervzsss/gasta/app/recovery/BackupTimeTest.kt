package com.ggervzsss.gasta.app.recovery

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupTimeTest {
    @Test fun calendarTimestampUsesDisplayZoneAndKeepsSeconds() {
        val at = Instant.parse("2026-12-31T15:59:58.773Z").toEpochMilli()
        assertEquals("Dec 31, 2026 · 11:59:58 PM", backupTime(at,ZoneId.of("Asia/Manila")))
        assertEquals("Jan 1, 2027 · 12:59:58 AM", backupTime(at,ZoneId.of("Asia/Tokyo")))
    }
}
