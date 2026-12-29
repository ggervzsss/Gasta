package com.ggervzsss.gasta.app

import android.content.ContextWrapper
import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.recovery.*
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import java.io.File
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class RecoveryJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"
    // Give each disposable ledger its own copies so repeated theme runs
    // cannot list or select a backup from another test.
    private val copies by lazy { File(context.noBackupFilesDir, db) }
    private fun newModel(): RecoveryModel {
        val isolated = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir() = copies
        }
        return RecoveryModel(isolated, LedgerBackups(store, clock))
    }

    @After fun removeTestCopies() { copies.deleteRecursively() }

    private fun icon(label: String) = node(hasContentDescription(label)).performClick()
    private fun capture(label: String) {
        ui.waitForIdle()
        captureFixtureWindow("$label-$theme")
    }

    @Test fun recoveryCopiesReturnToThePageThatOpenedThem() {
        lateinit var recovery: RecoveryModel
        show(dark = theme == "dark") { h, _ ->
            recovery = androidx.compose.runtime.remember { newModel() }
            Surface { RecoveryScreen(recovery, h, {}) }
        }
        tap("Restore from a file")
        tap("Recovery copies")
        node(hasText("These encrypted copies", substring = true)).assertIsDisplayed()
        icon("Back")
        node(hasText("Choose a backup")).assertIsDisplayed()
        icon("Back")
        tap("Recovery copies")
        icon("Back")
        node(hasText("Restore from a file")).performScrollTo().assertIsDisplayed()
        ui.runOnIdle { recovery.viewModelScope.cancel() }
    }

    @Test fun restoreTheVerifiedCopyAfterStartingFresh() {
        lateinit var recovery: RecoveryModel
        show(Purchase(5200), dark = theme == "dark") { h, _ ->
            val instance = androidx.compose.runtime.remember { newModel() }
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
