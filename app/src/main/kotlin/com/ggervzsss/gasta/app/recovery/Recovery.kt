package com.ggervzsss.gasta.app.recovery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.storage.backup.LedgerBackups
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
    val busy: Boolean = false,
    val result: String = "",
    val preview: RestorePreview? = null,
    val rollbacks: List<Long> = emptyList(),
)

@HiltViewModel
class RecoveryModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backups: LedgerBackups,
) : ViewModel() {
    val state = MutableStateFlow(RecoveryState())
    private var staged: ByteArray? = null
    private val folder get() = File(context.noBackupFilesDir, "rollback")

    init { runTask { RecoveryState() } }

    private fun runTask(task: suspend () -> RecoveryState) {
        val old = state.value
        if (old.busy || !state.compareAndSet(old, old.copy(busy = true))) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = task()
                state.value = result.copy(rollbacks = folder.listFiles().orEmpty().mapNotNull {
                    if (it.extension == "gasta") it.nameWithoutExtension.toLongOrNull() else null
                }.sortedDescending())
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                val message = when (e) {
                    is SecurityException -> "Folder permission lost. Select the folder again."
                    else -> "Couldn’t verify the operation. Check the passphrase, file, access and free space. Previous backups are kept."
                }
                state.value = old.copy(busy = false, result = message)
            }
        }
    }

    val schedule = context.preferences.data

    fun disableAutomatic() = runTask {
        Automatic.disable(context)
        RecoveryState(result = "Automatic backup turned off.")
    }

    fun export(tree: Uri, password: CharArray, automatic: Boolean) = runTask {
        try {
            val bytes = backups.export(password)
            context.writeBackup(tree, bytes)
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
        } finally { password.fill(0.toChar()) }
    }

    fun preview(uri: Uri?, rollback: Long?, password: CharArray) = runTask {
        try {
            val bytes = if (uri != null) context.readBackup(uri) else
                File(folder, "${requireNotNull(rollback)}.gasta").inputStream().use { PortableBackup.read(it) }
            val preview = backups.preview(bytes, password)
            staged = bytes
            RecoveryState(preview = preview)
        } finally { password.fill(0.toChar()) }
    }

    fun cancel() {
        if (!state.value.busy) {
            staged = null
            state.value = state.value.copy(preview = null, result = "")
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

    fun reset(expected: Cursor,password: CharArray) = runTask {
        try {
            backups.startFresh(expected,password) { saveRollback(it) }
            staged = null
            dismissPreviousAlerts()
            RecoveryState(result = "New ledger started. Restore the previous one from its encrypted rollback copy.")
        } finally { password.fill(0.toChar()) }
    }

    fun restore(preview: RestorePreview, password: CharArray) = runTask {
        try {
            backups.restore(preview, requireNotNull(staged), password) { saveRollback(it) }
            staged = null
            dismissPreviousAlerts()
            RecoveryState(result = "Restored. Previous records are available as an encrypted rollback copy.")
        } finally { password.fill(0.toChar()) }
    }
}

@Composable
fun RecoveryScreen(model: RecoveryModel, home: Dashboard, back: () -> Unit, restoreFirst: Boolean = false) {
    val ui by model.state.collectAsStateWithLifecycle()
    val schedule by model.schedule.collectAsStateWithLifecycle(androidx.datastore.preferences.core.emptyPreferences())
    var pickerInterrupted by remember { mutableStateOf(false) }
    var automatic by rememberSaveable { mutableStateOf(false) }
    val password = remember { TextFieldState() }
    val confirm = remember { TextFieldState() }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var choosingRollback by rememberSaveable { mutableStateOf<Long?>(null) }
    var restoring by rememberSaveable { mutableStateOf(restoreFirst) }
    var erase by remember { mutableStateOf<Cursor?>(null) }
    var showConfirm by remember { mutableStateOf(false) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let { tree ->
            val valid = password.text.isNotEmpty() && password.text.contentEquals(confirm.text)
            pickerInterrupted = !valid
            if (valid) model.export(tree, password.copySecret(), automatic)
            password.clearText(); confirm.clearText()
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let { uri ->
            choosingRollback = null; selected = uri.toString()
        }
    }
    val preview = ui.preview
    BackHandler(ui.busy) {}
    Page("Backup & recovery", { if (!ui.busy) { model.cancel(); back() } }) {
        if (ui.busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("Checking your records…")
            Text("Keep Gasta open while it verifies the encrypted file.", style = MaterialTheme.typography.bodyMedium)
            return@Page
        }
        if (pickerInterrupted && !restoring) {
            Text("Nothing was saved. Enter the passphrase again and choose the folder.", color = MaterialTheme.colorScheme.error)
        } else if (ui.result.isNotEmpty()) Text(ui.result)
        if (preview == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!restoring, { restoring = false; password.clearText(); confirm.clearText() }, { Text("Back up") })
                FilterChip(restoring, { restoring = true; password.clearText(); confirm.clearText() }, { Text("Restore") })
            }
            if (restoring) {
                Choice(if (selected == null) "Choose a backup" else "Change selected file") {
                    open.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*").putExtra(Intent.EXTRA_LOCAL_ONLY, true))
                }
                ui.rollbacks.forEach { at ->
                    Choice("Rollback copy", backupTime(at), choosingRollback == at) {
                        selected = null; choosingRollback = at
                    }
                }
            } else {
                Text("Keep the passphrase separately. Copy a verified backup to removable storage to protect against phone loss.")
                if (schedule[Automatic.folder] != null) {
                    Text("Daily backups enabled", style = MaterialTheme.typography.titleMedium)
                    Text("Folder · " + DocumentsContract.getTreeDocumentId(Uri.parse(schedule[Automatic.folder])))
                    schedule[Automatic.lastAttempt]?.let {
                        Text("Last attempt · " + backupTime(it))
                    }
                    schedule[Automatic.lastVerified]?.let {
                        Text("Last verified · " + backupTime(it))
                    }
                    schedule[Automatic.failure]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    TextButton({ model.disableAutomatic() }) { Text("Turn off automatic backup") }
                }
                Choice(if (schedule[Automatic.folder] != null) "Update daily backup settings" else "Also back up daily",
                    "Allow ongoing access to this folder and keep an encrypted copy of the passphrase on this phone. Android may delay backups.", automatic) {
                    automatic = !automatic
                }
            }
        } else {
            Text("Backup from " + backupTime(preview.exportedAt))
            Text("Replace this ledger?", style = MaterialTheme.typography.titleLarge)
            Line("Entries", preview.entryCount.toString())
            Line("Holdings", money(preview.position.holdings))
            Line("Accounts", preview.position.accounts.size.toString())
            Line("Available cash",money(preview.position.available))
            Line("Pending leftover",money(preview.position.pending.values.total()))
            Line("Open debts",preview.position.debts.values.count { it.due > 0 }.toString())
            Text("A verified copy of current records will be saved privately on this phone with the same passphrase. Unposted drafts will expire.")
        }
        SecretField("Backup passphrase", password)
        if (preview != null) {
            Primary("Review replacement", password.text.isNotEmpty()) { showConfirm = true }
            TextButton({ model.cancel(); password.clearText() }) { Text("Cancel") }
        } else if (restoring) {
            Primary("Preview backup", password.text.isNotBlank() && (selected != null || choosingRollback != null)) {
                model.preview(selected?.let(Uri::parse), choosingRollback, password.copySecret())
            }
        } else {
            SecretField("Confirm passphrase", confirm)
            Text("Use 12–256 characters. Forgotten passphrases cannot be recovered.")
            Primary("Choose folder and save", Character.codePointCount(password.text,0,password.text.length) in 12..256 && password.text.contentEquals(confirm.text)) {
                pickerInterrupted = false
                folder.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION))
            }
        }
        if (home.cursor.revision > 0 && preview == null && !restoring) {
            HorizontalDivider()
            TextButton({ erase = home.cursor; password.clearText(); confirm.clearText() }) {
                Text("Erase active ledger",color = MaterialTheme.colorScheme.error)
            }
        }
    }
    erase?.let { expected ->
        val phrase = remember { TextFieldState() }
        val again = remember { TextFieldState() }
        var typed by remember { mutableStateOf("") }
        Panel("Start a new ledger?", { erase = null }) {
            Text("This removes all active accounts, entries, plans and drafts. Your other backup files remain. An encrypted rollback copy will stay on this phone.")
            Line("Holdings",money(expected.position.holdings))
            if (schedule[Automatic.folder] != null) Text("Turn off daily backups before starting fresh.")
            SecretField("Rollback passphrase",phrase)
            SecretField("Confirm passphrase",again)
            Input("Type ERASE to confirm",typed,{ typed = it })
            Primary("Erase and start fresh", !ui.busy && typed == "ERASE" && phrase.text.contentEquals(again.text) &&
                Character.codePointCount(phrase.text,0,phrase.text.length) in 12..256 && schedule[Automatic.folder] == null) {
                erase = null
                model.reset(expected, phrase.copySecret())
            }
            TextButton({ erase = null }) { Text("Cancel") }
        }
    }
    if (showConfirm && preview != null) AlertDialog(onDismissRequest = { showConfirm = false },
        title = { Text("Replace all current records?") },
        text = { Text("Only the selected backup will be active. You can recover the previous ledger from its rollback copy.") },
        confirmButton = { TextButton({ showConfirm = false; model.restore(preview, password.copySecret()); password.clearText() }) { Text("Replace ledger") } },
        dismissButton = { TextButton({ showConfirm = false }) { Text("Cancel") } })
}

private fun TextFieldState.copySecret(): CharArray {
    val input = text
    return CharArray(input.length) { input[it] }
}

// Deliberately avoid rememberSaveable. Credentials must stay out of saved-state bundles.
@Composable
private fun SecretField(label: String, value: TextFieldState) {
    OutlinedSecureTextField(state = value, modifier = Modifier.fillMaxWidth(), label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        textObfuscationMode = TextObfuscationMode.Hidden)
}
