package com.ggervzsss.gasta.app.recovery

import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import com.ggervzsss.gasta.app.preferences
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import com.ggervzsss.gasta.storage.backup.BackupFileException
import com.ggervzsss.gasta.storage.backup.PortableBackup
import com.ggervzsss.gasta.storage.backup.RestorePreview
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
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

internal fun Context.writeBackup(tree: Uri, bytes: ByteArray): ByteArray {
    val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    val name = "Gasta-" + DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss").withZone(ZoneId.systemDefault()).format(Instant.now()) +
        "-" + newId().take(8) + ".gasta"
    val target = checkNotNull(DocumentsContract.createDocument(contentResolver, parent, "application/octet-stream", name))
    checkNotNull(contentResolver.openOutputStream(target, "w")).use { it.write(bytes) }
    return readBackup(target).also { check(it.contentEquals(bytes)) }
}

data class RecoveryState(
    val progress: String = "",
    val failed: Boolean = false,
    val result: String = "",
    val legacy: Boolean = false,
    val preview: RestorePreview? = null,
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
    private var stagedSecret: CharArray? = null
    private fun clearStaged() {
        staged?.fill(0)
        staged = null
        stagedSecret?.fill(0.toChar())
        stagedSecret = null
    }
    override fun onCleared() = clearStaged()

    private fun runTask(label: String, secret: CharArray? = null, task: suspend () -> RecoveryState) {
        val old = state.value
        if (old.busy || !state.compareAndSet(old, old.copy(progress = label))) {
            secret?.fill(0.toChar())
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                state.value = task()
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
        RecoveryState()
    }

    fun select(tree: Uri, daily: Boolean) = runTask("Saving backup settings") {
        Automatic.select(context, tree, daily)
        RecoveryState(preview = state.value.preview)
    }

    private suspend fun write(tree: Uri, bytes: ByteArray): ByteArray {
        val verified = context.writeBackup(tree, bytes)
        context.preferences.edit { it[Automatic.manualVerified] = System.currentTimeMillis() }
        return verified
    }

    fun export(tree: Uri, rememberFolder: Boolean) = runTask("Saving and verifying the backup") {
        write(tree, backups.exportPortable())
        if (rememberFolder) {
            try {
                Automatic.select(context, tree, daily = false)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@runTask RecoveryState(result = "Backup verified. Choose a folder again to keep access.")
            }
        }
        RecoveryState(result = "Backup saved and verified.")
    }

    fun preview(uri: Uri, password: CharArray? = null) = runTask("Checking backup", password) {
        val bytes = context.readBackup(uri)
        if (PortableBackup.encrypted(bytes) && password == null) return@runTask RecoveryState(legacy = true)
        val preview = backups.preview(bytes, password)
        clearStaged()
        staged = bytes
        stagedSecret = password?.copyOf()
        RecoveryState(preview = preview)
    }

    fun cancel() {
        if (!state.value.busy) {
            clearStaged()
            state.value = state.value.copy(preview = null, legacy = false, result = "", failed = false)
        }
    }

    private suspend fun saveCurrent(bytes: ByteArray): ByteArray {
        val prefs = schedule.first()
        check(prefs[Automatic.portable] == true)
        return write(requireNotNull(prefs[Automatic.folder]).toUri(), bytes)
    }

    private fun dismissPreviousAlerts() {
        try {
            context.getSystemService(android.app.NotificationManager::class.java).cancelAll()
        } catch (_: RuntimeException) {
            // The replacement has committed. Failure to dismiss a redacted alert must not invite a retry.
        }
    }

    fun reset(expected: Cursor) = runTask("Backing up current records") {
        check(!Automatic.enabled(schedule.first())) { "Turn off daily backup first." }
        backups.startFresh(expected, null, ::saveCurrent)
        clearStaged()
        dismissPreviousAlerts()
        RecoveryState(result = "New ledger started. Your previous records are in your backup folder.")
    }

    fun restore(preview: RestorePreview) = runTask("Verifying and restoring records") {
        backups.restore(preview, requireNotNull(staged), stagedSecret, null, ::saveCurrent)
        clearStaged()
        dismissPreviousAlerts()
        RecoveryState(result = "Backup restored.")
    }
}

internal fun recoveryMessage(e: Exception): String = when {
    e is SecurityException -> "Access was lost. Select the file or folder again."
    e is java.io.FileNotFoundException -> "File unavailable. Choose the file or folder again."
    e.message == "Turn off daily backup first." -> "Turn off daily backup before clearing the ledger."
    e is BackupFileException -> when (e.reason) {
        BackupFileException.Reason.Capacity ->
            "This ledger exceeds the backup limit. Keep this device and your previous backups. No records were replaced."
        BackupFileException.Reason.Incompatible ->
            "This backup needs a different version of Gasta. Choose a compatible file."
        BackupFileException.Reason.Unlock ->
            "Couldn’t unlock the backup. Check the original password or try another copy. A damaged file can also cause this."
        BackupFileException.Reason.WrongFile -> "Choose a Gasta backup with the .gasta extension."
        BackupFileException.Reason.Damaged ->
            "This backup is incomplete or damaged. Check your device date or choose a different copy."
    }
    e.message == "The ledger changed. Preview the backup again." ->
        "Your records changed. Cancel this preview and check the backup again."
    else -> "Couldn’t verify the operation. Check storage space and file access, then retry. Previous backups are kept."
}
