package com.ggervzsss.gasta.app.activity

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*

/** Keep transient read failures out of the activity crash path. Retry only the failing read. */
@Composable
internal fun LedgerRead(vararg keys: Any?, query: suspend () -> Unit) {
    var retry by remember(*keys) { mutableIntStateOf(0) }
    var failed by remember(*keys) { mutableStateOf(false) }
    LaunchedEffect(*keys, retry) {
        try {
            query()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    if (failed) AlertDialog(
        onDismissRequest = { failed = false },
        title = { Text("Couldn’t refresh this view") },
        text = { Text("The information here may be incomplete. Try reading it again before making changes.") },
        confirmButton = { TextButton({ failed = false; retry++ }) { Text("Try again") } },
        dismissButton = { TextButton({ failed = false }) { Text("Close") } },
    )
}
