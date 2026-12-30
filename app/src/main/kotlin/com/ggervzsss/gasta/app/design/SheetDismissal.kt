package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

// Each modal owns its own guard. A picker above an edited form can still close freely.
internal class SheetDismissal {
    var editors = 0
    var pending by mutableStateOf<(() -> Unit)?>(null)

    fun canLeave(action: () -> Unit): Boolean {
        if (editors == 0) return true
        pending = action
        return false
    }
}

internal val LocalSheetFinish = staticCompositionLocalOf<(() -> Unit) -> Unit> {
    error("A sheet result needs a sheet host")
}

/** Deliver a selection once the sheet has closed. Navigation inside the
 * same window and financial writes stay on their own state paths. */
@Composable
internal fun sheetFinish(): (() -> Unit) -> Unit = LocalSheetFinish.current

internal val LocalSheetDismissal = staticCompositionLocalOf<SheetDismissal?> { null }

/** Register only while this editor has changes that closing the current sheet would lose. */
@Composable
internal fun ProtectSheetChanges(changed: Boolean) {
    val sheet = LocalSheetDismissal.current ?: return
    if (changed) DisposableEffect(sheet) {
        sheet.editors++
        onDispose { sheet.editors-- }
    }
}

@Composable
internal fun guardedExit(action: () -> Unit): () -> Unit {
    val guard = checkNotNull(LocalSheetDismissal.current)
    return { if (guard.canLeave(action)) action() }
}

@Composable
internal fun DiscardChanges(keep: () -> Unit, title: String = "Discard changes?", discard: () -> Unit) {
    AlertDialog(
        onDismissRequest = keep,
        title = { Text(title) },
        text = { Text("Your unsaved changes will be lost.") },
        confirmButton = { Button(keep) { Text("Keep editing") } },
        dismissButton = {
            TextButton(discard) { Text("Discard", color = MaterialTheme.colorScheme.error) }
        },
    )
}

@Composable
internal fun SheetHandle(close: () -> Unit, modifier: Modifier = Modifier, label: String = "Close", enabled: Boolean = true) {
    val color = if (LocalGastaColors.current.dark) Color(0xFF9BB4CD) else Color(0xFF657E99)
    Box(
        modifier.size(84.dp, GastaSize.touch).clip(CircleShape).semantics {
            contentDescription = label
            if (enabled) dismiss { close(); true }
        }.clickable(enabled = enabled, role = Role.Button, onClick = close).padding(top = 15.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Spacer(Modifier.size(34.dp, 4.dp).background(color, CircleShape))
    }
}
