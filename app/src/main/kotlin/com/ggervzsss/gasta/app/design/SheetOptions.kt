package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.painterResource
import com.ggervzsss.gasta.app.R

/** These items only start a review or an editor. The caller owns the actual change. */
internal class SheetOption(val label: String, val destructive: Boolean = false, val select: () -> Unit)

@Composable
internal fun SheetOptions(label: String, enabled: Boolean, vararg options: SheetOption) {
    var open by remember(label, enabled) { mutableStateOf(false) }
    Box {
        IconButton({ open = true }, enabled = enabled) {
            Icon(painterResource(R.drawable.ic_more), label)
        }
        DropdownMenu(open, { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = {
                    Text(option.label, color = if (option.destructive) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface)
                }, onClick = {
                    open = false
                    option.select()
                })
            }
        }
    }
}
