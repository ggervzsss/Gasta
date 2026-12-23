package com.ggervzsss.gasta.app.entry

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.rotate
import com.ggervzsss.gasta.app.design.GastaSize
import com.ggervzsss.gasta.app.design.Illustration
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
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.Primary
import com.ggervzsss.gasta.app.design.LocalGastaColors
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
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
    onCategory: () -> Unit,
    onNote: () -> Unit,
    onSource: () -> Unit,
    onSave: () -> Unit,
    valid: Boolean,
    busy: Boolean,
    modifier: Modifier = Modifier,
    categoryArt: Int? = null,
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
    var navigation by rememberSaveable { mutableStateOf(false) }
    var caret by rememberSaveable { mutableIntStateOf(expression.length) }
    val current = AmountEditor(expression, caret.coerceIn(0, expression.length))
    fun press(key: Char) {
        val edited = current.press(key)
        caret = edited.offset
        if (edited.text != expression) onExpression(edited.text)
    }

    BoxWithConstraints(modifier.fillMaxWidth().calculatorKeys(::press)) {
        // Distribute spare height across the keys. Retain scrolling for compact windows and large type.
        val room = if (constraints.hasBoundedHeight) (maxHeight - 525.dp).coerceIn(0.dp, 140.dp) else 0.dp
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = GastaSize.gutter), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(room * .09f))
            AmountExpression(if (navigation || current.offset < expression.length)
                expression.take(current.offset) + "│" + expression.drop(current.offset) else expression)
            Text(
                text = when {
                    issue != null -> issue
                    amount != null && expression.any { it in OPERATORS } -> "= " + money(amount.cents) + "  ·  " + hint
                    else -> hint
                },
                color = if (issue != null || (complete && !valid)) colors.error else colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
            )
            Spacer(Modifier.height(room * .06f))
            EntryField("Category", category ?: "General", R.drawable.ic_category, onCategory, categoryArt)
            EntryField("Pay from", source, R.drawable.ic_wallet, onSource)
            EntryField("Add note", note, R.drawable.ic_edit, onNote)
            MoneyKeypad(navigation, { navigation = !navigation }, ::press,
                Modifier.padding(vertical = 6.dp + room * .075f), keyHeight = GastaSize.touch + room * .11f)
            val label = when {
                amount == null || amount.cents <= 0 -> "Save expense"
                amount.rounded -> "Save expense · ${money(amount.cents)} (rounded)"
                else -> "Save expense · ${money(amount.cents)}"
            }
            Primary(label, valid && complete && !busy, onSave)
            Spacer(Modifier.height(8.dp + room * .15f))
        }
    }
}

@Composable
internal fun Timestamp(time: String, onClick: () -> Unit) {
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
        Text(time, modifier = Modifier.padding(horizontal = 5.dp), style = MaterialTheme.typography.labelMedium)
        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(14.dp).rotate(90f))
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
            color = LocalGastaColors.current.amount,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            fontSize = if (wrap) minimumSize else style.fontSize,
            maxLines = if (wrap) Int.MAX_VALUE else 1,
            autoSize = if (wrap) null else TextAutoSize.StepBased(minimumSize, style.fontSize, 1.sp),
        )
    }
}

@Composable
private fun EntryField(label: String, value: String, icon: Int, onClick: () -> Unit, art: Int? = null) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { role = Role.Button },
        onClick = onClick,
        color = androidx.compose.ui.graphics.Color.Transparent,
    ) {
        Row(Modifier.padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (art != null) Illustration(art, 23.dp) else Icon(painterResource(icon), null, Modifier.size(19.dp), tint = colors.primary)
            if (value.isNotBlank() && LocalDensity.current.fontScale >= 1.3f) {
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.titleSmall)
                    Text(value, style = MaterialTheme.typography.titleSmall, color = colors.primary)
                }
            } else {
                Text(label, style = MaterialTheme.typography.titleSmall)
                Text(value, style = MaterialTheme.typography.titleSmall, color = colors.primary,
                    textAlign = TextAlign.End, modifier = Modifier.weight(1f), maxLines = 3,
                    overflow = TextOverflow.Ellipsis)
            }
            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(15.dp).rotate(90f), tint = colors.primary)
        }
    }
    androidx.compose.material3.HorizontalDivider(color = LocalGastaColors.current.hairline)
}
