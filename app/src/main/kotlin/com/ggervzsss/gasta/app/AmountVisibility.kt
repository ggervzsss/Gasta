package com.ggervzsss.gasta.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation3.runtime.NavKey
import com.ggervzsss.gasta.app.design.Illustration
import com.ggervzsss.gasta.app.design.Panel
import com.ggervzsss.gasta.app.design.Primary

internal fun NavKey.canBrowseMasked() = this == Home || this == History || this == Settings || this == Reminders

/**
 * A grant only spans a single task, including its child sheets. It cannot survive
 * a recreation or a trip to another app. Only the explicit preference updates
 * persistent storage. Save form state while its sensitive UI is out of composition.
 */
@Composable
internal fun AmountVisibility(
    masked: Boolean,
    requiresAmount: Boolean,
    cancel: () -> Unit,
    alwaysShow: () -> Unit,
    content: @Composable () -> Unit,
) {
    val protected = masked && requiresAmount
    var granted by remember(protected) { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { granted = false }
    val holder = rememberSaveableStateHolder()
    if (!protected || granted) {
        holder.SaveableStateProvider("ledger") { content() }
    } else {
        Surface(Modifier.fillMaxSize()) {
            Box(contentAlignment = Alignment.Center) { Illustration(R.drawable.art_wallet, size = 80.dp) }
        }
        Panel("Amounts hidden", cancel) {
            Text("This task needs amounts. Show them until you return or leave Gasta. Your Home balance stays hidden.")
            Primary("Show for this task") { granted = true }
            TextButton(alwaysShow, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Always show amounts") }
            TextButton(cancel, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Cancel") }
        }
    }
}
