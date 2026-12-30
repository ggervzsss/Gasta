package com.ggervzsss.gasta.app.entry

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Read one bounded page per open editor and ledger revision, never once per keypad tap. */
@Composable
internal fun entrySuggestions(model: GastaModel, home: Dashboard, draft: ManualDraft, cents: Long?): ExpenseSuggestions {
    val at = remember(draft.id, draft.at, home.today) {
        draft.at?.let(Instant::ofEpochMilli) ?: model.clock.instant()
    }
    val day = budgetDay(at)
    val head = home.cursor
    var examples by remember(head.generation, head.revision, day) { mutableStateOf(emptyList<ExpenseExample>()) }
    LaunchedEffect(head.generation, head.revision, day) {
        try {
            examples = withContext(Dispatchers.Default) {
                model.store.read(Period(day.minusDays(89).toString(), day.toString()), 500)
                    .mapNotNull(ExpenseExample::from)
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // An optional read must never block entering or saving an expense.
        }
    }
    val source = draft.plan.primary.takeIf { draft.plan.portions.isEmpty() && !draft.plan.fullAmount }
    return remember(examples, cents, at, draft.category, draft.note, source) {
        if (cents == null) ExpenseSuggestions() else examples.suggestExpense(
            cents, at, home.position.catalog, draft.category, draft.note, source,
        )
    }
}

@Composable
internal fun SuggestedField(
    label: String, icon: Int, open: () -> Unit, suggestion: String, accept: (() -> Unit)?, dismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val kind = if (label == "Category") "category" else "note"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Surface(open, Modifier.weight(1f).semantics { role = Role.Button },
            color = androidx.compose.ui.graphics.Color.Transparent) {
            Row(Modifier.heightIn(min = GastaSize.touch).padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(icon), null, Modifier.size(19.dp), tint = colors.primary)
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.titleSmall)
                    Text(suggestion, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(15.dp).rotate(90f), tint = colors.primary)
            }
        }
        if (accept != null) FilledTonalIconButton(accept) {
            Icon(painterResource(R.drawable.ic_plus), "Use suggested $kind, $suggestion", Modifier.size(19.dp))
        }
        IconButton(dismiss) {
            Icon(painterResource(R.drawable.ic_close), "Dismiss suggested $kind", Modifier.size(18.dp),
                tint = colors.onSurfaceVariant)
        }
    }
    HorizontalDivider(color = LocalGastaColors.current.hairline)
}

@Composable
internal fun ExpenseNote(note: String, suggestions: List<String>, close: () -> Unit, apply: (String) -> Unit) {
    Panel("Expense note", close) {
        val finish = sheetFinish()
        var value by rememberSaveable { mutableStateOf(note) }
        ProtectSheetChanges(value != note)
        Input("Note", value, { value = it })
        if (value.isEmpty() && suggestions.isNotEmpty()) {
            Text("Suggested from your expenses", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (text in suggestions) Choice(text) { value = text }
        }
        Primary("Done") { finish { apply(value) } }
    }
}

@Composable
internal fun EntryField(label: String, value: String, icon: Int, onClick: () -> Unit, art: Int? = null, detail: String? = null) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { role = Role.Button },
        onClick = onClick,
        color = androidx.compose.ui.graphics.Color.Transparent,
    ) {
        Row(Modifier.padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (art != null) Illustration(art, size = 23.dp) else Icon(painterResource(icon), null, Modifier.size(19.dp), tint = colors.primary)
            if (value.isNotBlank() && LocalDensity.current.fontScale >= 1.3f) {
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.titleSmall)
                    Text(value, style = MaterialTheme.typography.titleSmall, color = colors.primary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall)
                }
            } else {
                Text(label, style = MaterialTheme.typography.titleSmall)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(value, style = MaterialTheme.typography.titleSmall,
                        color = if (value == "Optional") colors.onSurfaceVariant else colors.primary,
                        textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                }
            }
            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(15.dp).rotate(90f), tint = colors.primary)
        }
    }
    androidx.compose.material3.HorizontalDivider(color = LocalGastaColors.current.hairline)
}
