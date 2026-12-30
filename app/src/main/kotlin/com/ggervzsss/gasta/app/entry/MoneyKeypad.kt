package com.ggervzsss.gasta.app.entry

import android.view.KeyEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ggervzsss.gasta.app.settings.Feedback
import com.ggervzsss.gasta.app.settings.interactionFeedback

private fun spokenLabel(key: Char): String? = when (key) {
    ERASE -> "Backspace"
    '.' -> "Decimal point"
    '+' -> "Plus"
    '−' -> "Minus"
    '×' -> "Multiply"
    '÷' -> "Divide"
    '=' -> "Calculate"
    'C' -> "Clear amount"
    '↔' -> "Show cursor navigation"
    '±' -> "Show operators"
    '⇤' -> "Start of amount"
    '⇥' -> "End of amount"
    '←' -> "Move cursor left"
    '→' -> "Move cursor right"
    else -> null
}

internal fun Modifier.calculatorKeys(press: (Char) -> Unit): Modifier = onPreviewKeyEvent { event ->
    val key = event.nativeKeyEvent
    if (key.action != KeyEvent.ACTION_DOWN || key.isCtrlPressed || key.isMetaPressed || key.isAltPressed) {
        return@onPreviewKeyEvent false
    }
    val input = when (key.keyCode) {
        KeyEvent.KEYCODE_DEL -> ERASE
        KeyEvent.KEYCODE_NUMPAD_DOT -> '.'
        KeyEvent.KEYCODE_NUMPAD_EQUALS -> '='
        KeyEvent.KEYCODE_CLEAR -> 'C'
        else -> when (val char = key.unicodeChar.toChar()) {
            in '0'..'9', '.', '+', '=' -> char
            '-' -> '−'
            '*' -> '×'
            '/' -> '÷'
            else -> return@onPreviewKeyEvent false
        }
    }
    press(input)
    true
}

@Composable
internal fun MoneyKeypad(
    navigation: Boolean, toggle: () -> Unit, press: (Char) -> Unit, modifier: Modifier = Modifier,
    keyHeight: Dp = 48.dp,
) {
    val scheme = MaterialTheme.colorScheme
    val pulse = interactionFeedback(Feedback.Keypad)
    val hold = interactionFeedback(Feedback.HoldMenu)
    fun tap(key: Char) {
        pulse()
        if (key == '±' || key == '↔') toggle() else press(key)
    }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(scheme.surfaceContainer)) {
            for (key in if (navigation) "⇤←→⇥" else "+−×÷") {
                PadButton(key, Modifier.weight(1f).heightIn(min = keyHeight), ::tap)
            }
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Column(Modifier.weight(3f)) {
                for (row in listOf("123", "456", "789", if (navigation) "±0." else "↔0.")) {
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { key ->
                            PadButton(key, Modifier.weight(1f).heightIn(min = keyHeight), ::tap)
                        }
                    }
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                PadButton('C', Modifier.fillMaxWidth().heightIn(min = keyHeight), ::tap)
                PadButton(ERASE, Modifier.fillMaxWidth().heightIn(min = keyHeight), ::tap) { hold(); press('C') }
                PadButton('=', Modifier.fillMaxWidth().weight(1f).clip(MaterialTheme.shapes.medium)
                    .background(scheme.surfaceContainer), ::tap)
            }
        }
    }
}

@Composable
private fun PadButton(key: Char, modifier: Modifier, press: (Char) -> Unit, clear: (() -> Unit)? = null) {
    val label = spokenLabel(key)
    val scheme = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.heightIn(min = 48.dp).clip(MaterialTheme.shapes.medium)
            .semantics { if (label != null) contentDescription = label }
            .combinedClickable(role = Role.Button, onLongClick = clear,
                onLongClickLabel = if (clear == null) null else "Clear amount", hapticFeedbackEnabled = false) {
                press(key)
            }.padding(vertical = 3.dp),
    ) {
        if (key == ERASE) BackspaceIcon()
        else Text(
            text = when (key) {
                'C' -> "Clear"
                '±' -> "+−×÷"
                else -> key.toString()
            },
            modifier = if (label == null) Modifier else Modifier.clearAndSetSemantics {},
            color = when {
                key == 'C' -> scheme.error
                key.isDigit() || key == '.' -> scheme.onSurface
                else -> scheme.primary
            },
            fontSize = if (key == 'C' || key == '±') 14.sp else 21.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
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
