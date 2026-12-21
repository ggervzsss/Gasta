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
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.ledger.*

@Composable
fun Top(title: String, back: () -> Unit, action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back) { Icon(painterResource(R.drawable.ic_back), "Back") }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        action()
    }
}

@Composable
fun Page(title: String, back: () -> Unit, action: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.systemBarsPadding().imePadding().padding(horizontal = 16.dp)) {
            Top(title, back, action)
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Panel(title: String, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = dismiss) { Icon(painterResource(R.drawable.ic_close), "Close") }
            }
            content()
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
fun Choice(label: String, detail: String = "", selected: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.primaryContainer else colors.surfaceContainer) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleMedium)
                if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodyMedium)
            }
            if (selected) Text("✓", fontWeight = FontWeight.Bold)
            else Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(18.dp))
        }
    }
}

@Composable
fun Input(label: String, text: String, change: (String) -> Unit, amount: Boolean = false) {
    OutlinedTextField(text, change, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true,
        shape = MaterialTheme.shapes.medium, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            keyboardType = if (amount) androidx.compose.ui.text.input.KeyboardType.Decimal else androidx.compose.ui.text.input.KeyboardType.Text))
}

@Composable
fun Primary(label: String, enabled: Boolean = true, click: () -> Unit) {
    Button(onClick = click, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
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
