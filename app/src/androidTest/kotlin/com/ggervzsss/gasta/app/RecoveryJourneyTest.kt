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
        val secret = newId()
        node(hasText("Back up now"))
        capture("backup")
        tap("Back up now")
        field("New passphrase", secret)
        field("Confirm passphrase", "mismatch")
        node(hasText("Choose folder and save")).assertIsNotEnabled()
        node(hasText("Passphrases don’t match."))
        field("Confirm passphrase", secret)
        node(hasText("Choose folder and save")).performScrollTo().assertIsEnabled()
        capture("create")
        icon("Back")
        val before = runBlocking { store.home() }
        tap("Erase and start fresh")
        node(hasText("Protect your recovery copy"))
        capture("reset")
        field("New passphrase", secret)
        field("Confirm passphrase", secret)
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
        field("Backup passphrase", newId())
        tap("Preview backup")
        node(hasText("Couldn’t unlock", substring = true))
        capture("wrong")
        assertEquals(0L, runBlocking { store.home().cursor.revision })
        field("Backup passphrase", secret)
        tap("Try again")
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
