package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.res.painterResource
import com.ggervzsss.gasta.app.R
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun fieldStyle(peso: Boolean) = if (peso) MaterialTheme.typography.headlineMedium.copy(
    fontSize = 24.sp, lineHeight = 31.sp, color = LocalGastaColors.current.amount, fontFeatureSettings = "tnum",
) else MaterialTheme.typography.titleMedium.copy(
    fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface,
)

@Composable
internal fun GastaField(
    label: String,
    value: String,
    change: (String) -> Unit,
    decimal: Boolean = false,
    peso: Boolean = decimal && "₱" in label,
    problem: String? = null,
    multiline: Boolean = false,
    preview: String? = null,
    caption: String? = null,
    labelIcon: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val theme = LocalGastaColors.current
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val border = when {
        focused -> colors.primary
        problem != null -> colors.outline
        else -> theme.fieldEdge
    }
    val style = fieldStyle(peso)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            labelIcon?.invoke()
            Text(label, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelLarge)
            if (caption != null) {
                Spacer(Modifier.weight(1f))
                Text(caption, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant)
            }
        }
        BasicTextField(
            value = value,
            onValueChange = change,
            singleLine = !multiline,
            minLines = if (multiline) 2 else 1,
            maxLines = if (multiline) 6 else 1,
            interactionSource = interactions,
            keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Text),
            textStyle = style,
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = label
                if (problem != null) error(problem)
            },
            decorationBox = { input ->
                val shape = MaterialTheme.shapes.medium
                Row(
                    Modifier.fillMaxWidth()
                        .background(theme.field, shape)
                        .border(if (focused) 2.dp else 1.dp, border, shape)
                        .heightIn(min = if (peso) 55.dp else 50.dp)
                        .padding(start = 14.dp, end = if (trailing == null && problem == null) 14.dp else 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (peso) Text("₱", Modifier.clearAndSetSemantics {}, style = style)
                    Box(Modifier.weight(1f).padding(vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                        // Keep the completion out of the IME, selection, clipboard and editable semantics.
                        if (preview != null) {
                            val hint = buildAnnotatedString {
                                append(value)
                                if (value.isNotEmpty()) addStyle(SpanStyle(color = Color.Transparent), 0, value.length)
                                append(preview.drop(value.length))
                            }
                            Text(hint, Modifier.clearAndSetSemantics {}, style = style,
                                color = colors.onSurfaceVariant, maxLines = 1)
                        }
                        input()
                    }
                    if (problem != null) FieldHelp(problem)
                    trailing?.invoke()
                }
            },
        )
    }
}

/** Keep incomplete input in place and expose the same explanation to touch and TalkBack. */
@Composable
private fun FieldHelp(message: String) {
    var open by remember(message) { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) {
            Icon(painterResource(R.drawable.ic_info), message, Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(open, { open = false }) {
            Text(message, Modifier.widthIn(max = 260.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}
