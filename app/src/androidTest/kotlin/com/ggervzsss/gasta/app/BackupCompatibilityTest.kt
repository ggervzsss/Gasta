package com.ggervzsss.gasta.app

import android.net.Uri
import androidx.compose.runtime.remember
import androidx.lifecycle.viewModelScope
import com.ggervzsss.gasta.app.recovery.*
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import java.io.File
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BackupCompatibilityTest : LedgerScreenFixture() {
    @Test fun splitAndArchiveSurvivePortableReplayAndRollback() {
        val note = OpenSheet("Gift", amount = 1000)
        show(OpenAccount("Bank", 1500), note) { _, _ -> }
        runBlocking {
            val backup = LedgerBackups(store, clock)
            val initial = store.home()
            val bank = initial.position.accounts.keys.single { it != wallet.id }
            val id = initial.position.sheets.keys.single()
            val source = requireNotNull(store.detail(id))
            val original = backup.exportPortable()
            val archive = source.entry.copy(action = note.copy(archived = true))
            store.save(initial.command(replace = listOf(archive), reason = "Archive"))
            val request = TransferRequest(mapOf(CASH to 3000L), null, mapOf(wallet.id to 1000L, bank to 2000L))
            val split = request.command(store.home(), clock.instant(), clock.zone, "Split")
            store.save(split)
            store.save(split)
            val updated = store.home()
            assertEquals(initial.position.holdings, updated.position.holdings)
            assertEquals(47000L, updated.position.available)
            assertEquals(3500L, updated.position.balance(bank))
            assertEquals(2, store.changes(id).size)
            assertEquals(0L, store.report(day).spending)
            val key = newId().toCharArray()
            try {
                lateinit var rollback: ByteArray
                backup.restore(backup.preview(original, null), original, null, key) {
                    rollback = it.copyOf()
                    rollback
                }
                assertEquals(initial.position, store.home().position)
                backup.restore(backup.preview(rollback, key), rollback, key, key) { it }
                assertEquals(updated.position, store.home().position)
                assertEquals(archive, store.detail(id)?.entry)
                assertEquals(2, store.read(day, 20).count { it.entry.action is Move })
            } finally {
                key.fill(0.toChar())
            }
        }
    }

    @Test fun restoreTreatAndRollBackToTheOriginalContribution() {
        val giver = PersonAmount("Kai", 4000)
        val buy = Purchase(4000, emptyMap(), contributions = listOf(giver))
        show(buy) { _, _ -> }
        runBlocking {
            val backup = LedgerBackups(store, clock)
            val key = newId().toCharArray()
            val home = store.home()
            val original = backup.exportPortable()
            val receipt = store.read(day, 10).single { it.entry.action == buy }.entry
            val edited = buy.copy(contributions = emptyList(), treatsReceived = listOf(giver))
            store.save(home.command(replace = listOf(receipt.copy(action = edited)), reason = "Correct share"))
            val corrected = backup.exportPortable()
            suspend fun restore(file: ByteArray, password: CharArray? = null): ByteArray {
                lateinit var rollback: ByteArray
                backup.restore(backup.preview(file, password), file, password, key) {
                    rollback = it.copyOf()
                    rollback
                }
                assertEquals(home.position, store.home().position)
                return rollback
            }
            try {
                restore(original)
                val rollback = restore(corrected)
                assertEquals(ShareKind.TreatReceived, store.people(day).single().kind)
                restore(rollback, key)
                assertEquals(ShareKind.Contribution, store.people(day).single().kind)
            } finally {
                key.fill(0.toChar())
            }
        }
    }

    @Test fun requestPasswordOnlyForOldEncryptedFiles() {
        var instance: RecoveryModel? = null
        show(Purchase(2000)) { _, _ ->
            instance = remember { RecoveryModel(context, LedgerBackups(store, clock)) }
        }
        ui.waitUntil(15_000) { instance != null }
        val recovery = requireNotNull(instance)
        val key = newId().toCharArray()
        val file = File.createTempFile("compatibility", ".gasta", context.cacheDir)
        val uri = Uri.fromFile(file)
        val backup = LedgerBackups(store, clock)
        fun waitForTask() = ui.waitUntil(30_000) { !recovery.state.value.busy }
        try {
            waitForTask()
            val original = runBlocking { store.home() }
            file.writeBytes(runBlocking { backup.export(key) })
            recovery.preview(uri)
            waitForTask()
            assertTrue(recovery.state.value.legacy)
            assertNull(recovery.state.value.preview)
            recovery.preview(uri, newId().toCharArray())
            waitForTask()
            assertTrue(recovery.state.value.failed)
            recovery.preview(uri, key.copyOf())
            waitForTask()
            assertEquals(original.position, recovery.state.value.preview?.position)
            recovery.cancel()
            assertFalse(recovery.state.value.legacy)
            file.writeBytes(runBlocking { backup.exportPortable() })
            recovery.preview(uri)
            waitForTask()
            assertFalse(recovery.state.value.legacy)
            assertEquals(original.position, recovery.state.value.preview?.position)
            assertEquals(original, runBlocking { store.home() })
        } finally {
            recovery.cancel()
            recovery.viewModelScope.cancel()
            key.fill(0.toChar())
            file.delete()
        }
    }
}
