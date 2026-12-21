package com.ggervzsss.gasta.app.reminders

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class AlertsTest {
    @Test fun overnightQuietHoursAndExplicitOptIn() {
        val preferences = Alerts()
        assertFalse(preferences.enabled)
        assertFalse(preferences.details)
        for (hour in 0..23) {
            assertEquals(hour >= 22 || hour < 7, preferences.quiet(LocalTime.of(hour,0)))
        }
        val noon = preferences.copy(quietStart="11:30",quietEnd="12:30")
        assertTrue(noon.quiet(LocalTime.NOON))
        assertFalse(noon.quiet(LocalTime.of(12,30)))
    }

    @Test fun billsUseCalendarDueDatesAndNeverFireBeforeRequestedTime() {
        val prefs = Alerts(enabled = true, bills = true)
        val due = LocalDate.of(2028,2,29)
        for (offset in -12L..14L) {
            val date = due.minusDays(offset)
            assertFalse(prefs.due(due,date.atTime(8,59)))
            assertEquals(offset in setOf(7L,3L,1L,0L,-1L,-8L),prefs.due(due,date.atTime(9,0)))
        }
    }
}
