package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.reminders.ReminderScreen
import com.ggervzsss.gasta.app.reminders.Alerts
import com.ggervzsss.gasta.app.reminders.configure
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ReminderJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("$label-$theme")
    }

    @Test fun permissionGatesAutomaticDeliveryAndChangesPersistWithoutLeaving() {
        val allowed = context.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
        val prompt = InstrumentationRegistry.getArguments().getString("notifications")
        org.junit.Assume.assumeTrue("Grant notifications or run the permission journey", allowed || prompt != null)
        runBlocking { context.configure(Alerts()) }
        show(dark = theme == "dark") { _, _ -> Surface { ReminderScreen(model, {}) } }
        ui.onNodeWithText("Save reminders").assertDoesNotExist()
        tap("Allow reminders")
        if (prompt == "deny") {
            node(hasText("Notification settings")).assertIsDisplayed()
            node(hasText("Allow reminders")).assertIsOff()
            ui.onNodeWithText("Delivery").assertDoesNotExist()
            assertEquals(Alerts(), runBlocking { model.reminders() })
            capture("denied")
            return
        }
        node(hasText("Payments")).assertIsOn()
        tap("Loans")
        tap("Unrecorded expenses")
        tap("Spending insights")
        node(hasText("Delivery"))
        capture("preferences")
        tap("Quiet hours")
        tap("Quiet from")
        field("Hour", "27")
        node(hasText("Use time")).assertIsNotEnabled()
        field("Hour", "09")
        node(hasText("PM")).assertIsSelected()
        tap("Use time", true)
        node(hasText("Done")).performScrollTo()
        capture("quiet")
        tap("Done")
        tap("Reminder timing")
        node(hasText("Minimum interval for tips"))
        capture("timing")
        tap("Done")
        node(hasText("21:00 – 07:00"))
        tap("Show details")
        tap("Show details")
        tap("Allow reminders")
        node(hasText("Allow reminders")).assertIsOff()
        val saved = runBlocking { model.reminders() }
        assertEquals(Alerts(loans = true, bills = true, idle = true, insight = true, quietStart = "21:00"), saved)
        tap("Allow reminders")
        node(hasText("Loans")).assertIsOn()
        node(hasText("21:00 – 07:00"))
        tap("Payments")
        tap("Loans")
        tap("Unrecorded expenses")
        tap("Spending insights")
        node(hasText("Allow reminders")).assertIsOff()
        assertFalse(runBlocking { model.reminders() }.enabled)
    }
}
