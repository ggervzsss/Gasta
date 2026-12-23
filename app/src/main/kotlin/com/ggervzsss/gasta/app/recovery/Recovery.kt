package com.ggervzsss.gasta.app.recovery

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

private enum class RecoveryPage { Main, Export, Daily, Restore, Copies, Erase }

@Composable
fun RecoveryScreen(model: RecoveryModel, home: Dashboard, back: () -> Unit, restoreFirst: Boolean = false) {
    val ui by model.state.collectAsStateWithLifecycle()
    val prefs by model.schedule.collectAsStateWithLifecycle<Preferences?>(null)
    val schedule = prefs
    val initial = if (restoreFirst) RecoveryPage.Restore else RecoveryPage.Main
    var page by rememberSaveable { mutableStateOf(initial) }
    var pickerInterrupted by remember { mutableStateOf(false) }
    val password = remember { TextFieldState() }
    val confirm = remember { TextFieldState() }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var rollback by rememberSaveable { mutableStateOf<Long?>(null) }
    var replace by remember { mutableStateOf(false) }
    val preview = ui.preview
    fun clear() {
        password.clearText()
        confirm.clearText()
        pickerInterrupted = false
        replace = false
    }
    fun go(target: RecoveryPage) {
        model.cancel()
        clear()
        selected = null
        rollback = null
        page = target
    }
    fun exit() {
        if (ui.busy) return
        if (preview != null) {
            model.cancel()
            clear()
        } else if (page == initial) {
            model.cancel()
            clear()
            back()
        } else go(if (page == RecoveryPage.Restore && rollback != null) RecoveryPage.Copies else initial)
    }
    BackHandler(onBack = ::exit)
    DisposableEffect(Unit) { onDispose { clear() } }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let { tree ->
            if (validPair(password, confirm)) {
                model.export(tree, password.copySecret(), page == RecoveryPage.Daily)
                clear()
            } else pickerInterrupted = true
        }
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let { uri ->
            go(RecoveryPage.Restore)
            selected = uri.toString()
        }
    }
    val title = if (preview != null) "Review backup" else when (page) {
        RecoveryPage.Main -> "Backup & recovery"
        RecoveryPage.Export -> "Back up now"
        RecoveryPage.Daily -> "Daily backup"
        RecoveryPage.Restore -> "Restore"
        RecoveryPage.Copies -> "Recovery copies"
        RecoveryPage.Erase -> "Start fresh"
    }
    Page(title, ::exit) {
        if (ui.busy || schedule == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(ui.progress.ifBlank { "Reading backup settings" })
            Text("Keep Gasta open until verification finishes.", style = MaterialTheme.typography.bodyMedium)
            return@Page
        }
        if (pickerInterrupted) Text("Nothing was saved. Re-enter the passphrase and choose the folder again.",
            color = MaterialTheme.colorScheme.error)
        if (ui.result.isNotBlank()) {
            if (ui.failed) Text(ui.result, color = MaterialTheme.colorScheme.error)
            else {
                StatusMessage(R.drawable.art_setting_backup, "Backup & recovery", ui.result)
                Primary("Done") { go(initial) }
                return@Page
            }
        }
        if (preview != null) {
            RestoreDetails(preview, password, { replace = true }, ::exit)
            return@Page
        }
        val path = schedule[Automatic.folder]
        when (page) {
            RecoveryPage.Main -> RecoveryOverview(schedule, home.cursor.revision > 0, ::go)
            RecoveryPage.Daily, RecoveryPage.Export -> {
                if (page == RecoveryPage.Daily) {
                    Text("Gasta keeps an encrypted copy of the passphrase on this phone and needs ongoing folder access. Android may delay delivery.")
                    if (path != null) {
                        Line("Folder", DocumentsContract.getTreeDocumentId(Uri.parse(path)))
                        schedule[Automatic.lastAttempt]?.let { Line("Last attempt", backupTime(it)) }
                        schedule[Automatic.failure]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        TextButton(model::disableAutomatic) { Text("Turn off daily backup") }
                        SettingsHeading("Update backup folder or passphrase")
                    }
                }
                NewPassphrase(password, confirm)
                Primary("Choose folder and save", validPair(password, confirm)) {
                    pickerInterrupted = false
                    folder.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION))
                }
            }
            RecoveryPage.Restore -> {
                val copy = rollback
                if (copy != null) Line("Recovery copy", backupTime(copy))
                Choice(if (selected == null) "Choose a backup" else "Change selected file",
                    if (selected == null) "Select an encrypted .gasta file" else "File selected") {
                    file.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*").putExtra(Intent.EXTRA_LOCAL_ONLY, true))
                }
                SecretField("Backup passphrase", password)
                Text("Unlock the file to verify its contents. Your current records stay in place during review.")
                Primary(if (ui.failed) "Try again" else "Preview backup",
                    password.text.isNotBlank() && (selected != null || copy != null)) {
                    model.preview(selected?.let(Uri::parse), copy, password.copySecret())
                }
                if (copy == null) Choice("Recovery copies", "Previous ledgers on this device") { go(RecoveryPage.Copies) }
            }
            RecoveryPage.Copies -> {
                Text("Use the passphrase you chose when you replaced or cleared that ledger. Copies stay on this device.")
                if (ui.rollbacks.isEmpty()) StatusMessage(R.drawable.art_setting_backup, "No recovery copies",
                    "Gasta creates one before replacing or clearing your ledger.")
                ui.rollbacks.forEach { time ->
                    Choice("Recovery copy", backupTime(time)) { go(RecoveryPage.Restore); rollback = time }
                }
            }
            RecoveryPage.Erase -> ResetLedger(home.cursor, password, confirm, path != null,
                { go(RecoveryPage.Daily) }, { expected ->
                    model.reset(expected, password.copySecret())
                    clear()
                }, ::exit)
        }
    }
    if (replace && preview != null && !ui.busy) AlertDialog(onDismissRequest = { replace = false },
        title = { Text("Replace all current records?") },
        text = { Text("Only this backup will be active. Find the previous ledger under Backup & recovery → Recovery copies.") },
        confirmButton = { TextButton({ model.restore(preview, password.copySecret()); clear() }) { Text("Replace ledger") } },
        dismissButton = { TextButton({ replace = false }) { Text("Cancel") } })
}

@Composable
private fun ColumnScope.RecoveryOverview(prefs: Preferences, hasRecords: Boolean, open: (RecoveryPage) -> Unit) {
    Illustration(R.drawable.art_setting_backup, 78.dp, Modifier.align(Alignment.CenterHorizontally))
    Text("Last verified backup", Modifier.align(Alignment.CenterHorizontally))
    Text(prefs.latestVerification()?.let { backupTime(it) } ?: "No verified backup",
        Modifier.align(Alignment.CenterHorizontally), style = MaterialTheme.typography.titleLarge,
        color = LocalGastaColors.current.amount)
    SettingsHeading("Back up")
    Choice("Daily backup", if (prefs[Automatic.folder] == null) "Off" else "On · Encrypted") { open(RecoveryPage.Daily) }
    prefs[Automatic.failure]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Choice("Back up now", "Save an encrypted copy") { open(RecoveryPage.Export) }
    SettingsHeading("Restore")
    Choice("Restore from a file", "Check the records before restoring") { open(RecoveryPage.Restore) }
    Choice("Recovery copies", "Return to a previous ledger") { open(RecoveryPage.Copies) }
    if (hasRecords) TextButton({ open(RecoveryPage.Erase) }, Modifier.fillMaxWidth()) {
        Text("Erase and start fresh", color = MaterialTheme.colorScheme.error)
    }
}

internal fun Preferences.latestVerification() = listOfNotNull(this[Automatic.lastVerified], this[Automatic.manualVerified]).maxOrNull()
