package com.ggervzsss.gasta.app.recovery

import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import com.ggervzsss.gasta.storage.backup.BackupFileException
import com.ggervzsss.gasta.storage.backup.PortableBackup
import com.ggervzsss.gasta.storage.backup.RestorePreview
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

internal fun backupTime(at: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofPattern("MMM d, uuuu · h:mm:ss a", Locale.ENGLISH)
        .withZone(zone).format(Instant.ofEpochMilli(at))

internal fun Context.readBackup(uri: Uri): ByteArray =
    checkNotNull(contentResolver.openInputStream(uri)).use { PortableBackup.read(it) }

internal fun Context.writeBackup(tree: Uri, bytes: ByteArray) {
    val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    val name = "Gasta-" + DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss").withZone(ZoneId.systemDefault()).format(Instant.now()) +
        "-" + newId().take(8) + ".gasta"
    val target = checkNotNull(DocumentsContract.createDocument(contentResolver, parent, "application/octet-stream", name))
    checkNotNull(contentResolver.openOutputStream(target, "w")).use { it.write(bytes) }
    check(readBackup(target).contentEquals(bytes))
}

data class RecoveryState(
    val progress: String = "",
    val failed: Boolean = false,
    val result: String = "",
    val preview: RestorePreview? = null,
    val rollbacks: List<Long> = emptyList(),
) {
    val busy get() = progress.isNotEmpty()
}

@HiltViewModel
class RecoveryModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backups: LedgerBackups,
) : ViewModel() {
    val state = MutableStateFlow(RecoveryState())
    private var staged: ByteArray? = null
    private val folder get() = File(context.noBackupFilesDir, "rollback")

    init { runTask("Finding recovery copies") { RecoveryState() } }

    private fun runTask(label: String, secret: CharArray? = null, task: suspend () -> RecoveryState) {
        val old = state.value
        if (old.busy || !state.compareAndSet(old, old.copy(progress = label))) {
            secret?.fill(0.toChar())
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = task()
                state.value = result.copy(rollbacks = folder.listFiles().orEmpty().mapNotNull {
                    if (it.extension == "gasta") it.nameWithoutExtension.toLongOrNull() else null
                }.sortedDescending())
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                state.value = old.copy(progress = "", result = recoveryMessage(e), failed = true)
            } finally {
                secret?.fill(0.toChar())
            }
        }
    }

    val schedule = context.preferences.data

    fun disableAutomatic() = runTask("Turning off daily backup") {
        Automatic.disable(context)
        RecoveryState(result = "Automatic backup turned off.")
    }

    fun export(tree: Uri, password: CharArray, automatic: Boolean) = runTask("Encrypting your ledger", password) {
        val bytes = backups.export(password)
        state.value = state.value.copy(progress = "Saving and verifying the backup")
        context.writeBackup(tree, bytes)
        try {
            context.preferences.edit { it[Automatic.manualVerified] = System.currentTimeMillis() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@runTask RecoveryState(result = "Backup saved and verified. Couldn’t update the saved date or daily settings.")
        }
        if (automatic) {
            try {
                Automatic.enable(context, tree, password)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@runTask RecoveryState(result =
                    "This backup was saved and verified. Daily backup settings could not be updated. Check folder access and try again.")
            }
        }
        RecoveryState(result = "Encrypted backup saved and verified.")
    }

    fun preview(uri: Uri?, rollback: Long?, password: CharArray) = runTask("Unlocking and checking the backup", password) {
        val bytes = if (uri != null) context.readBackup(uri) else
            File(folder, "${requireNotNull(rollback)}.gasta").inputStream().use { PortableBackup.read(it) }
        val preview = backups.preview(bytes, password)
        staged = bytes
        RecoveryState(preview = preview)
    }

    fun cancel() {
        if (!state.value.busy) {
            staged = null
            state.value = state.value.copy(preview = null, result = "", failed = false)
        }
    }

    private fun saveRollback(bytes: ByteArray): ByteArray {
        folder.mkdirs()
        val file = File(folder, "${System.currentTimeMillis()}.gasta")
        val pending = File.createTempFile("copy", ".pending", folder)
        try {
            pending.outputStream().use { it.write(bytes); it.fd.sync() }
            check(!file.exists() && pending.renameTo(file))
            return file.inputStream().use { PortableBackup.read(it) }
        } finally {
            pending.delete()
        }
    }

    private fun dismissPreviousAlerts() {
        try {
            context.getSystemService(android.app.NotificationManager::class.java).cancelAll()
        } catch (_: RuntimeException) {
            // The replacement has committed. Failure to dismiss a redacted alert must not invite a retry.
        }
    }

    fun reset(expected: Cursor,password: CharArray) = runTask("Protecting a recovery copy", password) {
        check(context.preferences.data.first()[Automatic.folder] == null) { "Turn off daily backup first." }
        backups.startFresh(expected,password) { saveRollback(it) }
        staged = null
        dismissPreviousAlerts()
        RecoveryState(result = "New ledger started. Restore the previous one from its encrypted recovery copy.")
    }

    fun restore(preview: RestorePreview, password: CharArray) = runTask("Verifying and restoring records", password) {
        backups.restore(preview, requireNotNull(staged), password) { saveRollback(it) }
        staged = null
        dismissPreviousAlerts()
        RecoveryState(result = "Restored. Previous records are available as an encrypted recovery copy.")
    }
}

internal fun recoveryMessage(e: Exception): String = when {
    e is SecurityException -> "Access was lost. Select the file or folder again."
    e is java.io.FileNotFoundException -> "File unavailable. Choose the file or folder again."
    e.message == "Turn off daily backup first." -> "Turn off daily backup before clearing the ledger."
    e is BackupFileException -> when (e.reason) {
        BackupFileException.Reason.Incompatible ->
            "This backup needs a different version of Gasta. Choose a compatible file."
        BackupFileException.Reason.Unlock ->
            "Couldn’t unlock the backup. Check your passphrase or try another copy. A damaged file can also cause this."
        BackupFileException.Reason.WrongFile -> "Choose an encrypted Gasta backup with the .gasta extension."
        BackupFileException.Reason.Damaged ->
            "This backup is incomplete or damaged. Check your device date or choose a different copy."
    }
    e.message == "The ledger changed. Preview the backup again." ->
        "Your records changed. Cancel this preview and check the backup again."
    else -> "Couldn’t verify the operation. Check storage space and file access, then retry. Previous backups are kept."
}
