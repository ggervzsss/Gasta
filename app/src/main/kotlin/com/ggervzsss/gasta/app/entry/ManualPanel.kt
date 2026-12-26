package com.ggervzsss.gasta.app.entry

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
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
import com.ggervzsss.gasta.app.design.*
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
    plan: Plan = Plan(),
    onPeople: () -> Unit = {},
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
    var typed by rememberSaveable { mutableStateOf(expression) }
    // A source-built total can arrive without a keypad press.
    LaunchedEffect(expression) {
        if (typed != expression) {
            caret = expression.length
            typed = expression
        }
    }
    val current = AmountEditor(expression, caret.coerceIn(0, expression.length))
    fun press(key: Char) {
        val edited = current.press(key)
        typed = edited.text
        caret = edited.offset
        if (edited.text != expression) onExpression(edited.text)
    }

    val label = when {
        amount == null || !complete -> "Save expense"
        amount.rounded -> "Save expense · ${money(amount.cents)} (rounded)"
        else -> "Save expense · ${money(amount.cents)}"
    }
    BoxWithConstraints(modifier.fillMaxWidth().calculatorKeys(::press).padding(horizontal = GastaSize.gutter)) {
        // Do not let an extra line on Save move the keys under a typing finger.
        val padding = ButtonDefaults.ContentPadding
        val layoutDirection = LocalLayoutDirection.current
        val available = maxWidth - padding.calculateLeftPadding(layoutDirection) - padding.calculateRightPadding(layoutDirection)
        val measurer = rememberTextMeasurer()
        val style = MaterialTheme.typography.titleMedium
        val compactLabel = complete && measurer.measure(label, style, softWrap = false).size.width > with(LocalDensity.current) { available.roundToPx() }
        val description = when {
            issue != null -> issue
            amount != null && (compactLabel || expression.any { it in OPERATORS }) -> {
                val precision = if (compactLabel && amount.rounded) " (rounded)" else ""
                "= ${money(amount.cents)}$precision  ·  $hint"
            }
            else -> hint
        }
        // Keep the amount in its own row. Fields can grow without displacing the keypad.
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val extra = (maxHeight - 613.dp).coerceIn(0.dp, 104.dp)
        val keyHeight = GastaSize.touch + extra / 8
        val readout = (55.dp * fontScale).coerceAtMost(88.dp)
        val footer = keyHeight * 5 + GastaSize.actionHeight + 28.dp
        val pinned = constraints.hasBoundedHeight &&
            maxHeight >= readout + footer + 110.dp * fontScale
        // On very short windows even the readout and one key may not fit together.
        val tiny = !constraints.hasBoundedHeight || maxHeight < readout + GastaSize.touch * 2
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().then(if (tiny) Modifier.verticalScroll(scroll) else Modifier)) {
            AmountExpression(current, navigation, Modifier.height(readout + extra / 5))
            val body = when {
                tiny -> Modifier
                pinned -> Modifier.weight(1f)
                else -> Modifier.weight(1f).verticalScroll(scroll)
            }
            Column(body) {
                val fields = if (pinned) Modifier.weight(1f).verticalScroll(rememberScrollState()) else Modifier
                Column(fields.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = description,
                        color = if (issue != null || (complete && !valid)) colors.error else colors.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 2.dp, bottom = 6.dp + extra / 8),
                    )
                    EntryField("Category", category ?: "General", R.drawable.ic_category, onCategory, categoryArt)
                    EntryField("Payment", source, R.drawable.ic_wallet, onSource)
                    EntryField("Paid for someone", plan.recipientLabel, R.drawable.ic_treat, onPeople,
                        detail = plan.recipientDetail)
                    EntryField("Add note", note, R.drawable.ic_edit, onNote)
                }
                MoneyKeypad(navigation, { navigation = !navigation }, ::press,
                    Modifier.padding(top = 8.dp, bottom = 8.dp), keyHeight = keyHeight)
                Primary(if (compactLabel) "Save expense" else label, valid && complete && !busy, onSave)
                Spacer(Modifier.height(12.dp))
            }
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
private fun AmountExpression(editor: AmountEditor, navigation: Boolean, modifier: Modifier) {
    val text = editor.text
    val caret = editor.offset
    val value = "₱" + when {
        navigation || caret < text.length -> text.take(caret) + "│" + text.drop(caret)
        else -> text.ifEmpty { "0" }
    }
    val style = MaterialTheme.typography.displayMedium
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val minimum = style.copy(fontSize = 20.sp)
        val layout = measurer.measure(value, minimum, softWrap = false)
        val width = constraints.maxWidth
        val overflow = layout.size.width > width
        val viewport = if (overflow) {
            val scroll = rememberScrollState()
            // Keep very long calculations on one line and follow the current edit position.
            LaunchedEffect(value, width, layout.size.width) {
                val x = layout.getCursorRect(caret + 1).left.toInt()
                scroll.scrollTo((x - width / 2).coerceIn(0, layout.size.width - width))
            }
            Modifier.horizontalScroll(scroll)
        } else Modifier
        Text(
            text = value, textAlign = TextAlign.Center,
            style = if (overflow) minimum else style, color = LocalGastaColors.current.amount,
            modifier = viewport.semantics { liveRegion = LiveRegionMode.Polite },
            maxLines = 1, softWrap = false,
            autoSize = if (overflow) null else TextAutoSize.StepBased(20.sp, style.fontSize, 1.sp),
        )
    }
}

@Composable
private fun EntryField(label: String, value: String, icon: Int, onClick: () -> Unit, art: Int? = null, detail: String? = null) {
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
