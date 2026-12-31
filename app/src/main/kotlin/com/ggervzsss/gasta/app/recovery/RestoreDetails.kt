package com.ggervzsss.gasta.app.recovery

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.ggervzsss.gasta.app.design.Input
import com.ggervzsss.gasta.app.design.Line
import com.ggervzsss.gasta.app.design.Primary
import com.ggervzsss.gasta.app.settings.DividerLine
import com.ggervzsss.gasta.app.settings.SettingsHeading
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.backup.RestorePreview

internal fun TextFieldState.copySecret(): CharArray {
    val input = text
    return CharArray(input.length) { input[it] }
}

// Credentials must stay out of saved-state bundles.
@Composable
internal fun SecretField(label: String, value: TextFieldState) {
    OutlinedSecureTextField(state = value, modifier = Modifier.fillMaxWidth(), label = { Text(label) },
        shape = MaterialTheme.shapes.medium, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        textObfuscationMode = TextObfuscationMode.Hidden)
}

@Composable
private fun Holdings(position: Position) {
    val held = position.holdings - position.personalHoldings
    Line(if (held > 0) "Your money" else "Holdings", money(position.personalHoldings))
    if (held > 0) Line("Held funds", money(held))
}

@Composable
internal fun RestoreDetails(preview: RestorePreview, replace: (() -> Unit)?, cancel: () -> Unit) {
    Text("Verified · " + backupTime(preview.exportedAt), color = MaterialTheme.colorScheme.primary)
    Line("Entries", preview.entryCount.toString())
    Line("Accounts", preview.position.accounts.size.toString())
    Holdings(preview.position)
    Line("Available cash", money(preview.position.available))
    Line("Pending leftovers", money(preview.position.pending.values.total()))
    Line("Open debts", preview.position.debts.values.count { it.due > 0 }.toString())
    DividerLine()
    Text("Restoring replaces your ledger. Unposted drafts will expire.")
    if (preview.expected.revision > 0) Text("Gasta will back up your current records first.")
    if (replace != null) {
        Primary("Review replacement", click = replace)
        TextButton(cancel, Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
internal fun ResetLedger(
    current: Cursor, automatic: Boolean,
    daily: () -> Unit, reset: (Cursor) -> Unit, cancel: () -> Unit,
) {
    val expected = remember { current }
    var typed by remember { mutableStateOf("") }
    Text("Remove all active accounts, entries, plans and drafts. Existing backups will stay intact.")
    Holdings(expected.position)
    if (automatic) {
        Text("Turn off daily backup before starting fresh.")
        Primary("Manage daily backup", click = daily)
    } else if (current != expected) {
        Text("The ledger changed. Reopen this screen to review the current balance.")
    } else {
        SettingsHeading("Back up before erasing")
        Text("Gasta will verify an unencrypted backup in your selected folder before clearing this ledger.")
        Input("Type ERASE to confirm", typed, { typed = it })
        Button({ reset(expected) }, Modifier.fillMaxWidth(), enabled = typed == "ERASE",
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
            Text("Erase and start fresh")
        }
    }
    TextButton(cancel, Modifier.fillMaxWidth()) { Text("Cancel") }
}
