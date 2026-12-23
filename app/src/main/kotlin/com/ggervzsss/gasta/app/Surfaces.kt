package com.ggervzsss.gasta.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.ggervzsss.gasta.app.design.GastaField
import com.ggervzsss.gasta.app.design.GastaSize
import com.ggervzsss.gasta.app.design.LocalGastaColors
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.ledger.*

@Composable
fun Top(title: String, back: () -> Unit, action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) { Icon(painterResource(R.drawable.ic_back), "Back") }
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        action()
    }
}

@Composable
fun Page(
    title: String, back: () -> Unit, action: @Composable () -> Unit = {},
    gap: androidx.compose.ui.unit.Dp = GastaSize.rowGap, content: @Composable ColumnScope.() -> Unit,
) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().imePadding().padding(horizontal = GastaSize.gutter)) {
            Top(title, back, action)
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(gap), content = content,
            )
        }
    }
}

@Composable
fun Panel(title: String, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    GastaSheet(title, dismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
        )
    }
}

/** Keep the heading and dismiss action reachable while either a lazy list or a form scrolls. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GastaSheet(title: String, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        shape = GastaSize.sheetShape,
        dragHandle = null,
        containerColor = colors.surfaceContainerLowest,
        contentColor = colors.onSurface,
        scrimColor = colors.scrim.copy(alpha = if (LocalGastaColors.current.dark) 0.47f else 0.32f),
    ) {
        Box(Modifier.fillMaxWidth().imePadding()) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = GastaSize.gutter).padding(top = 7.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp).heightIn(min = 58.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge,
                        maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    TextButton(onClick = dismiss, contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text("Close", Modifier.clearAndSetSemantics { contentDescription = "Close" })
                    }
                }
                content()
            }
            // Notices float over this window. Never remeasure the form or move its heading.
            FeedbackWindow(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), sheet = true)
        }
    }
}

@Composable
fun Line(label: String, value: String) {
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    if (value.length > 15 || scale >= 1.3f) {
        Column(Modifier.fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontWeight = FontWeight.SemiBold)
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun Choice(
    label: String, detail: String = "", selected: Boolean = false,
    leading: @Composable (() -> Unit)? = null, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick, Modifier.fillMaxWidth().semantics { if (selected) this.selected = true },
        shape = MaterialTheme.shapes.small,
        color = if (selected) colors.surfaceContainer else Color.Transparent, contentColor = colors.onSurface) {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleMedium)
                if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            Icon(painterResource(if (selected) R.drawable.ic_check else R.drawable.ic_chevron),
                null, Modifier.size(GastaSize.inlineIcon), tint = colors.primary)
        }
    }
}

@Composable
fun Input(label: String, text: String, change: (String) -> Unit, amount: Boolean = false) {
    GastaField(label, text, change, decimal = amount)
}

@Composable
fun Primary(label: String, enabled: Boolean = true, click: () -> Unit) {
    Button(
        onClick = click, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = GastaSize.actionHeight),
        shape = GastaSize.actionShape,
        colors = ButtonDefaults.buttonColors(containerColor = LocalGastaColors.current.button, contentColor = Color.White),
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun BalancePicker(position: Position, selected: String?, change: (String) -> Unit, includeCash: Boolean = true, except: String? = null) {
    if (includeCash && position.cashDay != null && except != CASH)
        Choice("Daily cash", money(position.available) + " available", selected == CASH) { change(CASH) }
    position.accounts.filter { !it.value.archived && it.key != except }.forEach { (id, a) ->
        Choice(a.name, money(a.balance), selected == id) { change(id) }
    }
}

internal val stringMapSaver = androidx.compose.runtime.saveable.mapSaver<androidx.compose.runtime.snapshots.SnapshotStateMap<String, String>>(
    save = { it.toMap() },
    restore = { saved -> mutableStateMapOf<String, String>().apply { saved.forEach { (key, value) -> put(key, value as String) } } },
)

fun String.cents(): Long? = runCatching { parsePesos(trim()) }.getOrNull()
fun Long.decimal(): String = java.math.BigDecimal.valueOf(this, 2).toPlainString()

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
