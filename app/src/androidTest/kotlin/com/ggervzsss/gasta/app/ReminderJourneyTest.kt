package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.reminders.ReminderScreen
import org.junit.Test

class ReminderJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("$label-$theme")
    }

    @Test fun validateTimingAndExplainPermissionBeforeAskingAndroid() {
        show(dark = theme == "dark") { _, _ -> Surface { ReminderScreen(model, {}) } }
        tap("Allow reminders")
        tap("Loans")
        tap("Unrecorded expenses")
        tap("Spending insights")
        node(hasText("Delivery"))
        val allowed = context.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
        val warning = ui.onNodeWithText("Android notifications are off.", substring = true)
        if (allowed) warning.assertDoesNotExist() else warning.assertExists()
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
        // In the granted run leave the fixture's delivery schedule untouched.
        if (allowed) {
            warning.assertDoesNotExist()
            node(hasText("21:00 – 07:00"))
            return
        }
        tap("Save reminders")
        node(hasText("Allow notifications?"))
        capture("permission")
        tap("Not now")
        node(hasText("21:00 – 07:00"))
        node(hasText("Loans")).assertIsOn()
        // Opt in only when an operator can answer the Android system prompt.
        if (InstrumentationRegistry.getArguments().getString("notifications") == "deny") {
            tap("Save reminders")
            tap("Continue")
            node(hasText("Permission denied.", substring = true)).performScrollTo().assertIsDisplayed()
            node(hasText("Notification settings")).assertIsDisplayed()
            capture("denied")
            node(hasText("Loans")).assertIsOn()
            node(hasText("21:00 – 07:00"))
        }
    }
}
