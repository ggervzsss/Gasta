package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R

@Composable
internal fun SuggestionActions(field: String, text: String, accept: (() -> Unit)?, dismiss: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (accept != null) FilledTonalIconButton(accept) {
            Icon(painterResource(R.drawable.ic_check), "Use suggested $field, $text", Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary)
        }
        IconButton(dismiss) {
            Icon(painterResource(R.drawable.ic_close), "Dismiss suggested $field", Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Leave the current account visible while offering an alternative. */
@Composable
internal fun AccountSuggestion(field: String, name: String, apply: () -> Unit) {
    var dismissed by rememberSaveable(name) { mutableStateOf(false) }
    if (dismissed) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Suggested · $name", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        SuggestionActions(field, name, apply) { dismissed = true }
    }
}

@Composable
internal fun SuggestionList(
    heading: String, options: List<String>, people: Boolean = false, select: (String) -> Unit,
) {
    if (options.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Text(heading, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        options.forEachIndexed { index, text ->
            if (index > 0) HorizontalDivider(color = LocalGastaColors.current.hairline)
            Surface({ select(text) }, Modifier.fillMaxWidth().semantics { role = Role.Button },
                shape = MaterialTheme.shapes.small, color = Color.Transparent) {
                Row(Modifier.heightIn(min = GastaSize.touch).padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (people) PersonInitial(text)
                    Text(text, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** Keep a single field mounted as history arrives and as the user types. Never shorten a proposed value. */
@Composable
internal fun SuggestingField(
    label: String, value: String, change: (String) -> Unit, field: String, options: List<String>,
    peso: Boolean = false, inlineAllowed: Boolean = true, problem: String? = null, caption: String? = null,
) {
    var dismissed by rememberSaveable { mutableStateOf(false) }
    var picked by rememberSaveable { mutableStateOf(false) }
    // Typing over an empty-field preview declines that candidate. Prefix completion
    // still works in editors that only offer suggestions after the first letters.
    var ignored by rememberSaveable { mutableStateOf<String?>(null) }
    val choices = if (dismissed || picked || problem != null) emptyList() else options.filterNot { it == ignored }
    val choose: (String) -> Unit = {
        picked = true
        change(it)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val single = choices.singleOrNull().takeIf { inlineAllowed }
        val preview = single?.takeIf {
            it.length > value.length && it.startsWith(value, ignoreCase = true) &&
                '\n' !in it && '\r' !in it
        }?.let { text ->
            val measure = rememberTextMeasurer()
            val style = fieldStyle(peso)
            val content = value + text.drop(value.length)
            val required = measure.measure(content, style, softWrap = false).size.width +
                if (peso) measure.measure("₱", style, softWrap = false).size.width else 0
            // Allow for both action targets, the field insets and the peso prefix spacing.
            val reserved = with(LocalDensity.current) { (GastaSize.touch * 2 + 32.dp).roundToPx() }
            text.takeIf { required <= constraints.maxWidth - reserved }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            GastaField(label, value, {
                picked = false
                if (value.isEmpty()) ignored = preview
                if (it.isEmpty()) ignored = null
                change(it)
            }, decimal = peso, peso = peso,
                problem = problem, preview = preview, caption = caption, trailing = if (preview == null) null else ({
                    SuggestionActions(field, if (peso) "₱$preview" else preview, { choose(preview) }) { dismissed = true }
                }))
            if (preview == null && choices.isNotEmpty()) {
                if (peso) FrequentAmounts(choices, choose)
                else SuggestionList("Suggestions", choices, select = choose)
            }
        }
    }
}
