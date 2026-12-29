package com.ggervzsss.gasta.app.activity

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Keep transient read failures out of the activity crash path. Retry only the failing read. */
@Composable
internal fun LedgerRead(vararg keys: Any?, onDismiss: () -> Unit = {}, query: suspend () -> Unit) {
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
    val dismiss = { failed = false; onDismiss() }
    if (failed) AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Couldn’t refresh this view") },
        text = { Text("The information here may be incomplete. Try reading it again before making changes.") },
        confirmButton = { TextButton({ failed = false; retry++ }) { Text("Try again") } },
        dismissButton = { TextButton(dismiss) { Text("Close") } },
    )
}

// Keep short reads invisible and give longer ones feedback without moving the controls.
@Composable
internal fun BoxScope.PendingRead() {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(200); slow = true }
    if (slow) LinearProgressIndicator(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp))
}
