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
import androidx.core.net.toUri
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.app.settings.SettingsHeading
import com.ggervzsss.gasta.ledger.*

private enum class RecoveryPage { Main, Export, Daily, Restore, Copies, Copy, Erase, Review }

@Composable
fun RecoveryScreen(model: RecoveryModel, home: Dashboard, back: () -> Unit) {
    val ui by model.state.collectAsStateWithLifecycle()
    val prefs by model.schedule.collectAsStateWithLifecycle<Preferences?>(null)
    val schedule = prefs
    val initial = RecoveryPage.Main
    var page by rememberSaveable { mutableStateOf(initial) }
    val password = remember { TextFieldState() }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var rollback by rememberSaveable { mutableStateOf<Long?>(null) }
    var viaRestore by rememberSaveable { mutableStateOf(false) }
    var replace by remember { mutableStateOf(false) }
    val preview = ui.preview
    fun clear() {
        password.clearText()
        replace = false
    }
    fun go(target: RecoveryPage) {
        model.cancel()
        clear()
        selected = null
        rollback = null
        if (target == RecoveryPage.Copies && page != RecoveryPage.Copy) viaRestore = page == RecoveryPage.Restore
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
        } else go(when (page) {
            RecoveryPage.Copy -> RecoveryPage.Copies
            RecoveryPage.Copies -> if (viaRestore) RecoveryPage.Restore else initial
            else -> initial
        })
    }
    DisposableEffect(Unit) { onDispose { clear() } }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let { tree ->
            model.export(tree, page == RecoveryPage.Daily)
        }
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) result.data?.data?.let { uri ->
            go(RecoveryPage.Restore)
            selected = uri.toString()
            model.preview(uri, null)
        }
    }
    val path = buildList {
        add(initial)
        if (viaRestore && (page == RecoveryPage.Copies || page == RecoveryPage.Copy)) add(RecoveryPage.Restore)
        if (page == RecoveryPage.Copy) add(RecoveryPage.Copies)
        if (page != initial) add(page)
        if (preview != null) add(RecoveryPage.Review)
    }
    NestedPages(path, ::exit) { screen ->
        val title = when (screen) {
            RecoveryPage.Review -> "Review backup"
            RecoveryPage.Main -> "Backup & recovery"
            RecoveryPage.Export -> "Back up now"
            RecoveryPage.Daily -> "Daily backup"
            RecoveryPage.Restore, RecoveryPage.Copy -> "Restore"
            RecoveryPage.Copies -> "Recovery copies"
            RecoveryPage.Erase -> "Start fresh"
        }
        // Keep the preview through its exit, but show progress and errors on
        // the front page even while a staged backup is being restored.
        val review = if (screen == RecoveryPage.Review) remember { preview } else null
        val current = screen == path.last()
        Page(title, ::exit) {
            if ((current && ui.busy) || schedule == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(ui.progress.ifBlank { "Reading backup settings" })
                Text("Keep Gasta open until verification finishes.", style = MaterialTheme.typography.bodyMedium)
                return@Page
            }
            if (current && ui.result.isNotBlank()) {
                if (ui.failed) Text(ui.result, color = MaterialTheme.colorScheme.error)
                else {
                    StatusMessage(R.drawable.art_setting_backup, "Backup & recovery", ui.result)
                    Primary("Done") { go(initial) }
                    return@Page
                }
            }
            val path = schedule[Automatic.folder]
            when (screen) {
                RecoveryPage.Review -> review?.let { RestoreDetails(it, { replace = true }, ::exit) }
                RecoveryPage.Main -> RecoveryOverview(schedule, home.cursor.revision > 0, ::go)
                RecoveryPage.Daily, RecoveryPage.Export -> {
                    if (screen == RecoveryPage.Daily) {
                        Text("Gasta needs ongoing access to the selected folder. Android may delay daily backups.")
                        if (path != null && schedule[Automatic.portable] != true) {
                            Text("Your current schedule still uses encryption. Choosing a folder below switches future daily copies to unencrypted files.")
                        }
                        if (path != null) {
                            Line("Folder", DocumentsContract.getTreeDocumentId(path.toUri()))
                            schedule[Automatic.lastAttempt]?.let { Line("Last attempt", backupTime(it)) }
                            schedule[Automatic.failure]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            TextButton(model::disableAutomatic) { Text("Turn off daily backup") }
                            SettingsHeading("Change daily backup folder")
                        }
                    }
                    Text("Portable backups are not encrypted. Anyone with the file can read your financial records, including past edits and deleted entries. Choose a private folder.",
                        color = MaterialTheme.colorScheme.onSurface)
                    Primary(if (screen == RecoveryPage.Daily) "Choose folder and enable daily backup" else "Choose folder and save") {
                        folder.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION))
                    }
                }
                RecoveryPage.Restore, RecoveryPage.Copy -> {
                    val copy = if (screen == RecoveryPage.Copy) remember { rollback } else null
                    if (copy != null) Line("Recovery copy", backupTime(copy))
                    Choice(if (selected == null) "Choose a backup" else "Change selected file",
                        if (selected == null) "Select a .gasta file from a trusted source" else "File selected") {
                        file.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("*/*").putExtra(Intent.EXTRA_LOCAL_ONLY, true))
                    }
                    if (ui.legacy) {
                        Text("This older file is encrypted. Enter its original password to open it.")
                        SecretField("Original password", password)
                    }
                    Text("Gasta checks the records before replacing anything.")
                    if (selected != null || copy != null) {
                        Primary(if (ui.failed) "Try again" else "Preview backup", !ui.legacy || password.text.isNotBlank()) {
                            model.preview(selected?.let(Uri::parse), copy, if (ui.legacy) password.copySecret() else null)
                            password.clearText()
                        }
                    }
                    if (copy == null) Choice("Recovery copies", "Previous ledgers on this device") { go(RecoveryPage.Copies) }
                }
                RecoveryPage.Copies -> {
                    Text("These encrypted copies are local to this installation. Save a portable backup before uninstalling Gasta.")
                    if (ui.rollbacks.isEmpty()) StatusMessage(R.drawable.art_setting_backup, "No recovery copies",
                        "Gasta creates one before replacing or clearing your ledger.")
                    ui.rollbacks.forEach { time ->
                        Choice("Recovery copy", backupTime(time)) { go(RecoveryPage.Copy); rollback = time; model.preview(null, time) }
                    }
                }
                RecoveryPage.Erase -> ResetLedger(home.cursor, path != null,
                    { go(RecoveryPage.Daily) }, { expected ->
                        model.reset(expected)
                        clear()
                    }, ::exit)
            }
        }
    }
    BackHandler(ui.busy, onBack = {})
    if (replace && preview != null && !ui.busy) AlertDialog(onDismissRequest = { replace = false },
        title = { Text("Replace all current records?") },
        text = { Text("Only this backup will be active. Find the previous ledger under Backup & recovery → Recovery copies.") },
        confirmButton = { TextButton({ model.restore(preview); clear() }) { Text("Replace ledger") } },
        dismissButton = { TextButton({ replace = false }) { Text("Cancel") } })
}

@Composable
private fun ColumnScope.RecoveryOverview(prefs: Preferences, hasRecords: Boolean, open: (RecoveryPage) -> Unit) {
    Illustration(R.drawable.art_setting_backup, size = 78.dp, modifier = Modifier.align(Alignment.CenterHorizontally))
    Text("Last verified backup", Modifier.align(Alignment.CenterHorizontally))
    Text(prefs.latestVerification()?.let { backupTime(it) } ?: "No verified backup",
        Modifier.align(Alignment.CenterHorizontally), style = MaterialTheme.typography.titleLarge,
        color = LocalGastaColors.current.amount)
    SettingsHeading("Back up")
    Choice("Daily backup", if (prefs[Automatic.folder] == null) "Off" else if (prefs[Automatic.portable] == true) "On · Portable" else "On · Encrypted") { open(RecoveryPage.Daily) }
    prefs[Automatic.failure]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Box(Modifier.guide(Tour.Copies)) {
        Choice("Back up now", "Save a portable .gasta file") { open(RecoveryPage.Export) }
    }
    SettingsHeading("Restore")
    Choice("Restore from a file", "Check the records before restoring") { open(RecoveryPage.Restore) }
    Choice("Recovery copies", "Return to a previous ledger") { open(RecoveryPage.Copies) }
    if (hasRecords) TextButton({ open(RecoveryPage.Erase) }, Modifier.fillMaxWidth()) {
        Text("Erase and start fresh", color = MaterialTheme.colorScheme.error)
    }
}

internal fun Preferences.latestVerification() = listOfNotNull(this[Automatic.lastVerified], this[Automatic.manualVerified]).maxOrNull()
