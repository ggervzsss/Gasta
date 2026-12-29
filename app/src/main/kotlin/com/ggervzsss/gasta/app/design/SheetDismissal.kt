package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

// Each modal owns its own guard. A picker above an edited form can still close freely.
internal class SheetDismissal {
    var editors = 0
    var confirming by mutableStateOf(false)

    fun canLeave(): Boolean {
        if (editors == 0) return true
        confirming = true
        return false
    }
}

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
internal fun DiscardChanges(keep: () -> Unit, discard: () -> Unit) {
    AlertDialog(
        onDismissRequest = keep,
        title = { Text("Discard changes?") },
        text = { Text("Your unsaved changes will be lost.") },
        confirmButton = {
            TextButton(discard) { Text("Discard", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(keep) { Text("Keep editing") } },
    )
}

@Composable
internal fun SheetHandle(close: () -> Unit, modifier: Modifier = Modifier, label: String = "Close", enabled: Boolean = true) {
    val color = if (LocalGastaColors.current.dark) Color(0xFF9BB4CD) else Color(0xFF657E99)
    Box(
        modifier.size(84.dp, GastaSize.touch).semantics {
            contentDescription = label
            if (enabled) dismiss { close(); true }
        }.clickable(enabled = enabled, role = Role.Button, onClick = close).padding(top = 15.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Spacer(Modifier.size(34.dp, 4.dp).background(color, CircleShape))
    }
}
