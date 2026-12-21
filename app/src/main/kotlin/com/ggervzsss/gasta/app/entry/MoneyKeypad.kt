package com.ggervzsss.gasta.app.entry

import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val ERASE = '⌫'
private const val OPERATORS = "+−×÷-*/"
private val rows = listOf("789÷", "456×", "123−", ".0⌫+")

private fun spokenLabel(key: Char): String? = when (key) {
    ERASE -> "Backspace"
    '.' -> "Decimal point"
    '+' -> "Plus"
    '−' -> "Minus"
    '×' -> "Multiply"
    '÷' -> "Divide"
    else -> null
}

/** Reduce one key press to draft text. The ledger is the only expression evaluator. */
internal fun applyKey(expression: String, key: Char): String {
    if (key == ERASE) return expression.dropLast(1)
    val lastNumber = expression.takeLastWhile { it !in OPERATORS }
    val next = when {
        key in OPERATORS -> when {
            expression.isEmpty() || expression.endsWith('.') -> expression
            lastNumber.isEmpty() -> expression.dropLast(1) + key
            else -> expression + key
        }
        key == '.' -> when {
            '.' in lastNumber -> expression
            lastNumber.isEmpty() -> expression + "0."
            else -> expression + '.'
        }
        key in '0'..'9' -> when {
            lastNumber.substringAfter('.', "").length >= 2 -> expression
            lastNumber == "0" -> expression.dropLast(1) + key
            else -> expression + key
        }
        else -> expression
    }
    return if (next.length <= 128) next else expression
}

internal fun Modifier.calculatorKeys(
    expression: String,
    onExpression: (String) -> Unit,
): Modifier = onPreviewKeyEvent { event ->
    val key = event.nativeKeyEvent
    if (key.action != KeyEvent.ACTION_DOWN || key.isCtrlPressed || key.isMetaPressed || key.isAltPressed) {
        return@onPreviewKeyEvent false
    }
    val input = when (key.keyCode) {
        KeyEvent.KEYCODE_DEL -> ERASE
        KeyEvent.KEYCODE_NUMPAD_DOT -> '.'
        else -> when (val char = key.unicodeChar.toChar()) {
            in '0'..'9', '.', '+' -> char
            '-' -> '−'
            '*' -> '×'
            '/' -> '÷'
            else -> return@onPreviewKeyEvent false
        }
    }
    val edited = applyKey(expression, input)
    if (edited != expression) onExpression(edited)
    true
}

@Composable
fun MoneyKeypad(
    expression: String,
    onExpression: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { key ->
                    val operator = key in OPERATORS
                    val label = spokenLabel(key)
                    val clear: (() -> Unit)? = if (key == ERASE) ({ onExpression("") }) else null
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(if (operator) scheme.secondaryContainer else scheme.surfaceVariant)
                            .semantics { if (label != null) contentDescription = label }
                            .combinedClickable(
                                role = Role.Button,
                                onLongClickLabel = if (clear != null) "Clear amount" else null,
                                onLongClick = clear,
                                hapticFeedbackEnabled = false,
                            ) {
                                val edited = applyKey(expression, key)
                                if (edited != expression) onExpression(edited)
                            }
                            .padding(vertical = 4.dp),
                    ) {
                        if (key == ERASE) {
                            BackspaceIcon()
                        } else {
                            Text(
                                text = key.toString(),
                                modifier = if (label == null) Modifier else Modifier.clearAndSetSemantics {},
                                style = MaterialTheme.typography.titleLarge,
                                color = if (operator) scheme.onSecondaryContainer else scheme.onSurface,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackspaceIcon() {
    val tint = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(24.dp)) {
        val unit = size.width / 24f
        val line = 1.8f * unit
        val outline = Path().apply {
            moveTo(unit * 2, unit * 12)
            lineTo(unit * 8, unit * 5)
            lineTo(unit * 20, unit * 5)
            quadraticTo(unit * 22, unit * 5, unit * 22, unit * 7)
            lineTo(unit * 22, unit * 17)
            quadraticTo(unit * 22, unit * 19, unit * 20, unit * 19)
            lineTo(unit * 8, unit * 19)
            close()
        }
        drawPath(outline, tint, style = Stroke(line, join = StrokeJoin.Round))
        drawLine(tint, Offset(11f, 9f) * unit, Offset(17f, 15f) * unit, line, StrokeCap.Round)
        drawLine(tint, Offset(11f, 15f) * unit, Offset(17f, 9f) * unit, line, StrokeCap.Round)
    }
}
