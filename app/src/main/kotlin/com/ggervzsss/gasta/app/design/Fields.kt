package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun GastaField(
    label: String,
    value: String,
    change: (String) -> Unit,
    decimal: Boolean = false,
    peso: Boolean = decimal && "₱" in label,
    problem: String? = null,
    multiline: Boolean = false,
    labelIcon: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val theme = LocalGastaColors.current
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val border = when {
        problem != null -> colors.error
        focused -> colors.primary
        else -> theme.fieldEdge
    }
    val style = if (peso) MaterialTheme.typography.headlineMedium.copy(
        fontSize = 24.sp, lineHeight = 31.sp, color = theme.amount, fontFeatureSettings = "tnum",
    ) else MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, color = colors.onSurface)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            labelIcon?.invoke()
            Text(label, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelLarge)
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
                        .padding(start = 14.dp, end = if (trailing == null) 14.dp else 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (peso) Text("₱", Modifier.clearAndSetSemantics {}, style = style)
                    Box(Modifier.weight(1f).padding(vertical = 8.dp)) { input() }
                    trailing?.invoke()
                }
            },
        )
        if (problem != null) Text(problem, color = colors.error, style = MaterialTheme.typography.bodySmall)
    }
}
