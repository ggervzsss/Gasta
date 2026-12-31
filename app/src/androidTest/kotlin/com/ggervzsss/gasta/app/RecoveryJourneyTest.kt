package com.ggervzsss.gasta.app

import android.net.Uri
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.test.*
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.app.recovery.*
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import java.io.File
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class RecoveryJourneyTest : LedgerScreenFixture() {
    private val theme = InstrumentationRegistry.getArguments().getString("theme") ?: "light"

    @Test fun backupControlsAndRestorePreviewDoNotReplaceRecords() {
        lateinit var recovery: RecoveryModel
        show(Purchase(5200), dark = theme == "dark") { home, _ ->
            recovery = remember { RecoveryModel(context, LedgerBackups(store, clock)) }
            Surface { RecoveryScreen(recovery, home, {}) }
        }
        node(hasText("Last verified backup"))
        node(hasText("Daily backup")).assertIsOff()
        node(hasText("Back up now")).assertIsNotEnabled()
        node(hasText("Choose & save")).assertIsEnabled()
        ui.onNodeWithText("Recovery copies").assertDoesNotExist()
        captureFixtureWindow("backup-$theme")
        tap("Erase and start fresh")
        node(hasText("Choose folder")).assertIsDisplayed()
        ui.onNodeWithText("Type ERASE to confirm").assertDoesNotExist()
        node(hasContentDescription("Back")).performClick()
        node(hasText("Restore from a file")).performScrollTo().assertIsDisplayed()
        val file = File.createTempFile("review", ".gasta", context.cacheDir)
        val before = runBlocking { store.home() }
        try {
            file.writeBytes(runBlocking { LedgerBackups(store, clock).exportPortable() })
            recovery.preview(Uri.fromFile(file))
            node(hasText("Review backup"))
            node(hasText("Choose folder")).performScrollTo().assertIsEnabled()
            node(hasContentDescription("Back")).performClick()
            assertEquals(before, runBlocking { store.home() })
        } finally {
            recovery.viewModelScope.cancel()
            file.delete()
        }
    }

    @Test fun verifyPortableBackupBeforeResetAndRestore() {
        show(Purchase(5200)) { _, _ -> }
        val file = File.createTempFile("before-reset", ".gasta", context.cacheDir)
        try {
            runBlocking {
                val backups = LedgerBackups(store, clock)
                val original = store.home()
                assertTrue(runCatching {
                    backups.startFresh(original.cursor, null) { it.copyOf(it.size - 1) }
                }.isFailure)
                assertEquals(original, store.home())
                backups.startFresh(original.cursor, null) {
                    file.writeBytes(it)
                    file.readBytes()
                }
                val empty = store.home()
                assertEquals(0L, empty.cursor.revision)
                val saved = file.readBytes()
                val preview = backups.preview(saved)
                backups.restore(preview, saved, null, null) { error("No records to protect") }
                val restored = store.home()
                assertEquals(original.position, restored.position)
                assertEquals(5200L, store.report(day).spending)
                assertTrue(runCatching {
                    backups.restore(backups.preview(saved), saved, null, null) { byteArrayOf() }
                }.isFailure)
                assertEquals(restored, store.home())
                assertTrue(runCatching { backups.restore(preview, saved, null, null) { it } }.isFailure)
                assertEquals(restored, store.home())
            }
        } finally {
            file.delete()
        }
    }
}
