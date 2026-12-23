package com.ggervzsss.gasta.app.recovery

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.backup.RestorePreview

internal fun TextFieldState.copySecret(): CharArray {
    val input = text
    return CharArray(input.length) { input[it] }
}

internal fun validPair(password: TextFieldState, confirm: TextFieldState) = password.text.isNotBlank() &&
    Character.codePointCount(password.text, 0, password.text.length) in 12..256 &&
    password.text.contentEquals(confirm.text)

// Credentials must stay out of saved-state bundles.
@Composable
internal fun SecretField(label: String, value: TextFieldState) {
    OutlinedSecureTextField(state = value, modifier = Modifier.fillMaxWidth(), label = { Text(label) },
        shape = MaterialTheme.shapes.medium, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        textObfuscationMode = TextObfuscationMode.Hidden)
}

@Composable
internal fun NewPassphrase(password: TextFieldState, confirm: TextFieldState) {
    Text("Use 12–256 characters. Store the passphrase separately. Gasta can’t recover it for you.")
    SecretField("New passphrase", password)
    SecretField("Confirm passphrase", confirm)
    if (confirm.text.isNotEmpty() && !password.text.contentEquals(confirm.text)) {
        Text("Passphrases don’t match.", color = MaterialTheme.colorScheme.error)
    }
}

@Composable
internal fun RestoreDetails(preview: RestorePreview, password: TextFieldState, replace: () -> Unit, cancel: () -> Unit) {
    Text("Verified · " + backupTime(preview.exportedAt), color = MaterialTheme.colorScheme.primary)
    Line("Entries", preview.entryCount.toString())
    Line("Accounts", preview.position.accounts.size.toString())
    Line("Holdings", money(preview.position.holdings))
    Line("Available cash", money(preview.position.available))
    Line("Pending leftovers", money(preview.position.pending.values.total()))
    Line("Open debts", preview.position.debts.values.count { it.due > 0 }.toString())
    DividerLine()
    Text("Restoring replaces your ledger. Gasta first saves an encrypted recovery copy with this backup’s passphrase. Unposted drafts will expire.")
    SecretField("Backup passphrase", password)
    Primary("Review replacement", password.text.isNotBlank(), replace)
    TextButton(cancel, Modifier.fillMaxWidth()) { Text("Cancel") }
}

@Composable
internal fun ResetLedger(
    current: Cursor, password: TextFieldState, confirm: TextFieldState, automatic: Boolean,
    daily: () -> Unit, reset: (Cursor) -> Unit, cancel: () -> Unit,
) {
    val expected = remember { current }
    var typed by remember { mutableStateOf("") }
    Text("Remove all active accounts, entries, plans and drafts. Existing backups will stay intact.")
    Line("Holdings", money(expected.position.holdings))
    if (automatic) {
        Text("Turn off daily backup before starting fresh.")
        Primary("Manage daily backup", click = daily)
    } else if (current != expected) {
        Text("The ledger changed. Reopen this screen to review the current balance.")
    } else {
        SettingsHeading("Protect your recovery copy")
        Text("Gasta will verify an encrypted copy before clearing this ledger. Find it in Backup & recovery → Recovery copies.")
        NewPassphrase(password, confirm)
        Input("Type ERASE to confirm", typed, { typed = it })
        Button({ reset(expected) }, Modifier.fillMaxWidth(), enabled = typed == "ERASE" && validPair(password, confirm),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
            Text("Erase and start fresh")
        }
    }
    TextButton(cancel, Modifier.fillMaxWidth()) { Text("Cancel") }
}
