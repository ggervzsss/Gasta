package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.settings.LocalPreferences
import com.ggervzsss.gasta.ledger.*
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Suggestions are optional. A slow read, a failed read or an opt-out must never block the form. */
@Composable
internal fun formHistory(
    model: GastaModel, home: Dashboard, kind: HistoryKind, time: Long? = null,
    enabled: Boolean = LocalPreferences.current.transactionSuggestions,
): FormHistory? {
    if (!enabled) return null
    val head = home.cursor
    val at = remember(head.generation, head.revision, home.today, time) {
        time?.let(Instant::ofEpochMilli) ?: model.clock.instant()
    }
    var history by remember(head.generation, head.revision, kind, at) { mutableStateOf<FormHistory?>(null) }
    LaunchedEffect(head.generation, head.revision, kind, at) {
        try {
            history = withContext(Dispatchers.Default) { FormHistory(model.store.examples(kind, at), at) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // Keep ordinary manual entry available.
        }
    }
    return history
}

@Composable
internal fun Suggestions(field: String, options: List<String>, apply: (String) -> Unit) {
    var dismissed by rememberSaveable { mutableStateOf(false) }
    if (dismissed || options.isEmpty()) return
    Column {
        options.forEach { text ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                FilledTonalIconButton({ apply(text) }) {
                    Icon(painterResource(R.drawable.ic_plus), "Use suggested $field, $text", Modifier.size(19.dp))
                }
                if (text == options.first()) DismissSuggestions(field) { dismissed = true }
                else Spacer(Modifier.width(GastaSize.touch))
            }
        }
    }
}

@Composable
private fun DismissSuggestions(field: String, dismiss: () -> Unit) {
    IconButton(dismiss) {
        Icon(painterResource(R.drawable.ic_close), "Dismiss $field suggestions", Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun FrequentAmounts(values: List<Long>, apply: (String) -> Unit) {
    var dismissed by rememberSaveable { mutableStateOf(false) }
    if (dismissed || values.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (amount in values) {
                OutlinedButton({ apply(amount.decimal()) }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text(money(amount).removeSuffix(".00"))
                }
            }
        }
        DismissSuggestions("amount") { dismissed = true }
    }
}

@Composable
internal fun MovementHints(
    history: MovementHistory?, amount: String, maximum: Long, setAmount: (String) -> Unit,
    note: String, setNote: (String) -> Unit, label: String = "Note (optional)",
) {
    val choices = remember(history, maximum) { history?.amounts.orEmpty().filter { it <= maximum } }
    if (amount.isEmpty()) FrequentAmounts(choices, setAmount)
    val days = remember(history, amount) { amount.cents()?.let { history?.recurringDays(it) } ?: 0 }
    if (days >= 3) {
        Text("Same amount on $days of the last 28 days", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Input(label, note, setNote)
    val notes = remember(history, amount, note) { history?.notes(amount.cents(), note).orEmpty() }
    Suggestions("note", notes, setNote)
}
