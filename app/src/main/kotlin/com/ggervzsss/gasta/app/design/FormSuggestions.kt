package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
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
internal fun FrequentAmounts(values: List<String>, apply: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (value in values) {
            OutlinedButton({ apply(value) }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                Text("₱$value")
            }
        }
    }
}

@Composable
internal fun MovementAmount(
    history: MovementHistory?, amount: String, maximum: Long, problem: String?,
    label: String = "Amount", setAmount: (String) -> Unit,
) {
    val usual = history?.usualAmount?.takeIf { it <= maximum }
    val choices = remember(history, maximum) {
        val amounts = if (usual == null) history?.amounts.orEmpty().filter { it <= maximum } else listOf(usual)
        amounts.map { it.decimal().removeSuffix(".00") }
    }
    val days = remember(history, amount) { amount.cents()?.let { history?.recurringDays(it) } ?: 0 }
    SuggestingField(label, amount, setAmount, "amount", if (amount.isEmpty()) choices else emptyList(),
        peso = true, inlineAllowed = usual != null, problem = problem,
        caption = if (days >= 3) "Used on $days of 28 days" else null)
}

@Composable
internal fun MovementNote(
    history: MovementHistory?, amount: String, note: String, label: String = "Note (optional)", setNote: (String) -> Unit,
) {
    val options = remember(history, amount, note) { history?.notes(amount.cents(), note).orEmpty() }
    SuggestingField(label, note, setNote, "note", options)
}
