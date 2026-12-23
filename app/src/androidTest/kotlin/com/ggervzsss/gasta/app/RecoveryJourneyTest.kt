package com.ggervzsss.gasta.app

import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.recovery.*
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class RecoveryJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    private fun icon(label: String) = node(hasContentDescription(label)).performClick()
    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("$label-$theme")
    }

    @Test fun restoreTheVerifiedCopyAfterStartingFresh() {
        lateinit var recovery: RecoveryModel
        show(Purchase(5200), dark = theme == "dark") { h, _ ->
            val instance = androidx.compose.runtime.remember { RecoveryModel(context, LedgerBackups(store, clock)) }
            recovery = instance
            Surface { RecoveryScreen(instance, h, {}) }
        }
        node(hasText("Back up now"))
        capture("backup")
        tap("Back up now")
        node(hasText("Portable backups are not encrypted", substring = true))
        ui.onNodeWithText("New passphrase").assertDoesNotExist()
        node(hasText("Choose folder and save")).performScrollTo().assertIsEnabled()
        capture("create")
        icon("Back")
        val before = runBlocking { store.home() }
        tap("Erase and start fresh")
        node(hasText("Protect your recovery copy"))
        capture("reset")
        field("Type ERASE to confirm", "erase")
        node(hasText("Erase and start fresh")).assertIsNotEnabled()
        field("Type ERASE to confirm", "ERASE")
        tap("Erase and start fresh")
        node(hasText("Done"))
        assertEquals(0L, runBlocking { store.home().cursor.revision })
        tap("Done")
        tap("Recovery copies")
        node(hasText("Recovery copy"))
        capture("copies")
        tap("Recovery copy")
        node(hasText("Review replacement")).performScrollTo().assertIsDisplayed()
        ui.onRoot().captureFixture("preview-$theme")
        tap("Review replacement")
        node(hasText("Replace ledger"))
        capture("replace")
        node(hasText("Cancel") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        assertEquals(0L, runBlocking { store.home().cursor.revision })
        tap("Review replacement")
        node(hasText("Replace ledger")).performClick()
        node(hasText("Done"))
        capture("restored")
        val after = runBlocking { store.home() }
        assertNotEquals(before.cursor.generation, after.cursor.generation)
        assertEquals(before.position, after.position)
        assertEquals(5200L, runBlocking { store.report(day) }.spending)
        assertEquals(2, recovery.state.value.rollbacks.size)
        ui.runOnIdle { recovery.viewModelScope.cancel() }
    }
}
