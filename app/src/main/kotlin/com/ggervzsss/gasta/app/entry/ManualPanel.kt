package com.ggervzsss.gasta.app.entry

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.ledger.calculate
import com.ggervzsss.gasta.ledger.money

@Composable
fun ManualPanel(
    expression: String,
    onExpression: (String) -> Unit,
    hint: String,
    category: String?,
    note: String,
    source: String,
    time: String,
    onCategory: () -> Unit,
    onNote: () -> Unit,
    onSource: () -> Unit,
    onTime: () -> Unit,
    onSave: () -> Unit,
    valid: Boolean,
    busy: Boolean,
    modifier: Modifier = Modifier,
) {
    val calculation = remember(expression) {
        try {
            Result.success(calculate(expression))
        } catch (invalid: IllegalArgumentException) {
            Result.failure(invalid)
        }
    }
    val amount = calculation.getOrNull()
    val complete = amount != null && amount.cents > 0
    val incomplete = expression.isEmpty() || expression.last() in ".+−×÷-*/"
    val issue = if (incomplete) null else calculation.exceptionOrNull()?.message
    val colors = MaterialTheme.colorScheme

    BoxWithConstraints(modifier.fillMaxWidth().calculatorKeys(expression, onExpression)) {
        // Center the amount in extra height. A short window scrolls as a unit, including Save.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            Timestamp(time, onTime)
            AmountExpression(expression)
            Text(
                text = issue ?: hint,
                color = if (issue != null || (complete && !valid)) colors.error else colors.primary,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 3.dp, bottom = 12.dp),
            )
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                EntryField("Category", category.orEmpty(), R.drawable.ic_category, onCategory, Modifier.weight(1.1f))
                EntryField("Add note", note, R.drawable.ic_edit, onNote, Modifier.weight(1f))
            }
            FundingSource(source, onSource, Modifier.padding(top = 7.dp))
            MoneyKeypad(expression, onExpression, Modifier.padding(vertical = 10.dp))
            Button(
                onClick = onSave,
                enabled = valid && complete && !busy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    disabledContainerColor = colors.surfaceVariant,
                    disabledContentColor = colors.onSurfaceVariant,
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                val label = when {
                    amount == null || amount.cents <= 0 -> "Save expense"
                    amount.rounded -> "Save expense · ${money(amount.cents)} (rounded)"
                    else -> "Save expense · ${money(amount.cents)}"
                }
                Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun Timestamp(time: String, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.primary
    TextButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = "Change date and time" },
    ) {
        Canvas(Modifier.size(16.dp)) {
            val stroke = 1.6.dp.toPx()
            drawCircle(color, radius = size.width * 0.43f, style = Stroke(stroke))
            drawLine(color, center, center - Offset(0f, size.height * 0.24f), stroke, StrokeCap.Round)
            drawLine(color, center, center + Offset(size.width * 0.16f, size.height * 0.1f), stroke, StrokeCap.Round)
        }
        Text(time, modifier = Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun AmountExpression(expression: String) {
    val value = "₱" + expression.removePrefix("₱").ifEmpty { "0" }
    val style = MaterialTheme.typography.displayMedium
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val minimumSize = 20.sp
        val wrap = measurer.measure(
            text = value,
            style = style.copy(fontSize = minimumSize),
            softWrap = false,
        ).size.width > constraints.maxWidth
        Text(
            text = value,
            textAlign = TextAlign.Center,
            style = style,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            fontSize = if (wrap) minimumSize else style.fontSize,
            maxLines = if (wrap) Int.MAX_VALUE else 1,
            autoSize = if (wrap) null else TextAutoSize.StepBased(minimumSize, style.fontSize, 1.sp),
        )
    }
}

@Composable
private fun EntryField(
    label: String,
    value: String,
    icon: Int,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.heightIn(min = 48.dp).semantics {
            role = Role.Button
            if (value.isNotBlank()) contentDescription = label
        },
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainer,
        contentColor = colors.onSurface,
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(icon), null, Modifier.size(18.dp), tint = colors.primary)
            Text(
                text = value.ifBlank { label },
                style = MaterialTheme.typography.labelMedium,
                maxLines = if (value.isBlank()) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FundingSource(source: String, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { role = Role.Button },
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainer,
        contentColor = colors.onSurface,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_wallet), null, Modifier.size(18.dp), tint = colors.primary)
            Text("Pay from", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            Text(
                source,
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
            )
            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(16.dp), tint = colors.primary)
        }
    }
}
