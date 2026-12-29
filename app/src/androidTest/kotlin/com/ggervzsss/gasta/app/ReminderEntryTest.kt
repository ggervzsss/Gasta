package com.ggervzsss.gasta.app

import android.app.PendingIntent
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test

/** Send the same Android activity intent as a reminder tap, without posting an alert. */
class ReminderEntryTest {
    companion object {
        @JvmStatic @BeforeClass fun isolated() = returningUserFixture()
    }

    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun await(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        val nodes = ui.onAllNodes(matcher)
        ui.waitUntil(15000) { nodes.fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
        return nodes.onLast()
    }

    @Test fun waitForExplicitDiscardBeforeOpeningReminder() {
        val activity = ui.activity
        val ledger = (activity.application as GastaApplication).ledger.get()
        await(hasText("Set budget"))
        val before = runBlocking {
            val home = ledger.home()
            assertEquals(0L, home.cursor.revision)
            val opening = Entry(Start(50000), System.currentTimeMillis(), ZoneId.systemDefault().id)
            ledger.save(home.command(add = listOf(opening)))
            ledger.home().cursor
        }
        fun icon(label: String) = await(hasContentDescription(label)).performClick()
        fun tap(label: String) = await(hasText(label) and hasClickAction()).performClick()
        await(hasText("₱500.00"))
        icon("Manual Expense")
        tap("7")
        tap("3")
        val save = hasText("Save expense · ₱73.00")
        await(save).assertIsEnabled()
        val request = Intent(activity, MainActivity::class.java).setAction("gasta.Reports")
            .setIdentifier(newId()).putExtra("generation", before.generation)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        PendingIntent.getActivity(activity, 0, request, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT).send()
        await(hasText("Reminder waiting.", substring = true))
        await(save).assertIsEnabled()
        icon("Close expense entry")
        tap("Keep editing")
        await(save).assertIsEnabled()
        icon("Close expense entry")
        tap("Discard")
        await(hasText("Analytics")).assertIsDisplayed()
        icon("Back")
        await(hasText("₱500.00"))
        icon("Manual Expense")
        await(hasText("Save expense")).assertIsNotEnabled()
        assertEquals(before, runBlocking { ledger.home().cursor })
    }
}
