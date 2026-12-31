package com.ggervzsss.gasta.app.recovery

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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.app.settings.DividerLine
import com.ggervzsss.gasta.app.settings.ToggleRow
import com.ggervzsss.gasta.ledger.*

private enum class RecoveryPage(val title: String) {
    Main("Backup & recovery"), Restore("Restore"), Erase("Start fresh"), Review("Review backup")
}

private enum class FolderAction { Set, Save, Enable }

@Composable
fun RecoveryScreen(model: RecoveryModel, home: Dashboard, back: () -> Unit) {
    val ui by model.state.collectAsStateWithLifecycle()
    val prefs by model.schedule.collectAsStateWithLifecycle<Preferences?>(null)
    val schedule = prefs
    var page by rememberSaveable { mutableStateOf(RecoveryPage.Main) }
    val password = remember { TextFieldState() }
    var selected by rememberSaveable { mutableStateOf<Uri?>(null) }
    var action by rememberSaveable { mutableStateOf(FolderAction.Set) }
    var keepDaily by rememberSaveable { mutableStateOf(false) }
    var firstFolder by rememberSaveable { mutableStateOf(false) }
    var replace by remember { mutableStateOf(false) }
    val preview = ui.preview
    fun go(target: RecoveryPage) {
        model.cancel()
        password.clearText()
        replace = false
        selected = null
        page = target
    }
    fun exit() {
        if (ui.busy) return
        val leaving = page == RecoveryPage.Main && preview == null
        go(RecoveryPage.Main)
        if (leaving) back()
    }
    DisposableEffect(Unit) { onDispose { password.clearText() } }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.data?.takeIf { result.resultCode == android.app.Activity.RESULT_OK }?.let { tree ->
            when (action) {
                FolderAction.Set -> model.select(tree, keepDaily)
                FolderAction.Enable -> model.select(tree, true)
                FolderAction.Save -> model.export(tree, rememberFolder = firstFolder)
            }
        }
    }
    fun choose(request: FolderAction) {
        keepDaily = schedule?.let(Automatic::enabled) == true
        firstFolder = schedule?.get(Automatic.folder) == null
        action = request
        folder.launch(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION))
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.data?.takeIf { result.resultCode == android.app.Activity.RESULT_OK }?.let { uri ->
            go(RecoveryPage.Restore)
            selected = uri
            model.preview(uri)
        }
    }
    fun pickFile() {
        file.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*").putExtra(Intent.EXTRA_LOCAL_ONLY, true))
    }
    val path = buildList {
        add(RecoveryPage.Main)
        if (preview != null) add(RecoveryPage.Review)
        else if (page != RecoveryPage.Main) add(page)
    }
    NestedPages(path, ::exit) { screen ->
        val review = if (screen == RecoveryPage.Review) remember { preview } else null
        val current = screen == path.last()
        Page(screen.title, ::exit) {
            if ((current && ui.busy) || schedule == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(ui.progress.ifBlank { "Reading backup settings" })
                Text("Keep Gasta open until verification finishes.", style = MaterialTheme.typography.bodyMedium)
                return@Page
            }
            if (current && ui.result.isNotBlank() && screen != RecoveryPage.Main) {
                Text(ui.result, color = if (ui.failed) MaterialTheme.colorScheme.error else LocalGastaColors.current.amount)
                if (!ui.failed) {
                    Primary("Done") { go(RecoveryPage.Main) }
                    return@Page
                }
            }
            val tree = schedule[Automatic.folder]?.takeIf { schedule[Automatic.portable] == true }
            val needsFolder = tree == null && (screen == RecoveryPage.Erase || (review?.expected?.revision ?: 0) > 0)
            when (screen) {
                RecoveryPage.Main -> RecoveryOverview(schedule, home.cursor.revision > 0, ui, model,
                    ::choose, ::pickFile, { go(RecoveryPage.Erase) })
                RecoveryPage.Restore -> {
                    Choice("Choose another file", "Select a .gasta file") { pickFile() }
                    if (ui.legacy) {
                        Text("This older file is encrypted. Enter its original password to open it.")
                        SecretField("Original password", password)
                    }
                    selected?.let { uri ->
                        Primary(if (ui.failed) "Try again" else "Preview backup", !ui.legacy || password.text.isNotBlank()) {
                            model.preview(uri, if (ui.legacy) password.copySecret() else null)
                            password.clearText()
                        }
                    }
                }
                RecoveryPage.Review, RecoveryPage.Erase -> when {
                    needsFolder -> {
                        review?.let { RestoreDetails(it, null, ::exit) }
                        Text("Choose a private folder for a verified backup of your current records first. Anyone with the file can read it.")
                        if (schedule[Automatic.folder] != null) {
                            Text("Turn off the encrypted schedule before using portable backups.")
                            Primary("Backup settings") { go(RecoveryPage.Main) }
                        } else Primary("Choose folder") { choose(FolderAction.Set) }
                    }
                    screen == RecoveryPage.Review -> review?.let { RestoreDetails(it, { replace = true }, ::exit) }
                    else -> ResetLedger(home.cursor, Automatic.enabled(schedule), ::exit, model::reset, ::exit)
                }
            }
        }
    }
    BackHandler(ui.busy, onBack = {})
    if (replace && preview != null && !ui.busy) AlertDialog(onDismissRequest = { replace = false },
        title = { Text("Replace all current records?") },
        text = { Text(if (preview.expected.revision > 0)
            "Gasta will save and verify an unencrypted backup in your selected folder before replacing your records."
            else "The records from this file will become your active ledger.") },
        confirmButton = { TextButton({ replace = false; model.restore(preview) }) { Text("Replace ledger") } },
        dismissButton = { TextButton({ replace = false }) { Text("Cancel") } })
}

@Composable
private fun ColumnScope.RecoveryOverview(
    prefs: Preferences, hasRecords: Boolean, ui: RecoveryState, model: RecoveryModel,
    choose: (FolderAction) -> Unit, restore: () -> Unit, erase: () -> Unit,
) {
    val tree = prefs[Automatic.folder]?.toUri()
    val daily = Automatic.enabled(prefs)
    val legacy = tree != null && prefs[Automatic.portable] != true
    Illustration(R.drawable.art_setting_backup, size = 72.dp, modifier = Modifier.align(Alignment.CenterHorizontally))
    Text("Last verified backup", Modifier.align(Alignment.CenterHorizontally))
    Text(prefs.latestVerification()?.let { backupTime(it) } ?: "No verified backup",
        Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge,
        color = LocalGastaColors.current.amount)
    if (ui.result.isNotBlank()) Text(ui.result,
        color = if (ui.failed) MaterialTheme.colorScheme.error else LocalGastaColors.current.amount)
    DividerLine()
    ToggleRow("Daily backup", daily, if (legacy) "Encrypted · Turn off to switch to portable files"
        else "Android may delay automatic backups.") { enabled ->
        when {
            !enabled -> model.disableAutomatic()
            tree == null -> choose(FolderAction.Enable)
            else -> model.select(tree, true)
        }
    }
    if (!legacy) Choice("Backup folder", tree?.let { DocumentsContract.getTreeDocumentId(it) }
        ?: "Choose a private folder") { choose(FolderAction.Set) }
    prefs[Automatic.failure]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Text("Portable backups are unencrypted. Anyone with the file can read your records, including past edits and deleted entries.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.fillMaxWidth().guide(Tour.Copies), horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Primary("Back up now", tree != null && !legacy) { model.export(requireNotNull(tree), false) }
        }
        OutlinedButton({ choose(FolderAction.Save) }, Modifier.weight(1f).heightIn(min = GastaSize.actionHeight),
            contentPadding = PaddingValues(8.dp), shape = GastaSize.actionShape) {
            Text("Choose & save", textAlign = TextAlign.Center)
        }
    }
    DividerLine()
    Choice("Restore from a file", "Review a .gasta file before replacing records", onClick = restore)
    if (hasRecords) TextButton(erase, Modifier.fillMaxWidth()) {
        Text("Erase and start fresh", color = MaterialTheme.colorScheme.error)
    }
}

internal fun Preferences.latestVerification() = listOfNotNull(this[Automatic.lastVerified], this[Automatic.manualVerified]).maxOrNull()
