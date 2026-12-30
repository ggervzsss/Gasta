package com.ggervzsss.gasta.app.entry

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.ExpenseSuggestions
import com.ggervzsss.gasta.ledger.Calculation
import com.ggervzsss.gasta.ledger.money

internal val KeypadBottomGap = 12.dp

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
    suggestions: ExpenseSuggestions = ExpenseSuggestions(),
    useNote: (String) -> Unit = {},
    useCategory: (String) -> Unit = {},
    useBoth: (String, String) -> Unit = { _, _ -> },
    reclaimed: Dp = 0.dp,
    keypadModifier: Modifier = Modifier,
    calculation: Result<Calculation> = remember(expression) { evaluateAmount(expression) },
) {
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
        // Spend the dock space on reach, keeping key sizes and scroll mode stable.
        val expandedHeight = maxHeight - reclaimed
        val extra = (expandedHeight - 613.dp).coerceIn(0.dp, 104.dp)
        val keyHeight = GastaSize.touch + extra / 8
        val pairWidth = maxWidth * .6f
        val readout = (55.dp * fontScale).coerceAtMost(88.dp)
        val footer = keyHeight * 5 + GastaSize.actionHeight + 16.dp + KeypadBottomGap
        val pinned = constraints.hasBoundedHeight &&
            expandedHeight >= readout + footer + 110.dp * fontScale
        // On very short windows even the readout and one key may not fit together.
        val tiny = !constraints.hasBoundedHeight || expandedHeight < readout + GastaSize.touch * 2
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().then(if (tiny) Modifier.verticalScroll(scroll) else Modifier)) {
            AmountExpression(current, navigation, Modifier.height(readout + extra / 5))
            val body = when {
                tiny -> Modifier
                pinned -> Modifier.weight(1f)
                else -> Modifier.weight(1f).verticalScroll(scroll)
            }
            Column(body) {
                // Save belongs to the form. Spare room stays below it as the keys move.
                val form = if (pinned) Modifier.weight(1f) else Modifier
                Column(form) {
                    val fields = if (pinned) Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()) else Modifier
                    Column(fields.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        var skipCategory by rememberSaveable(expression) { mutableStateOf(false) }
                        var skipNote by rememberSaveable(expression) { mutableStateOf(false) }
                        val suggested = suggestions.category.takeUnless { skipCategory }
                        val best = suggestions.bestNote.takeUnless { skipNote }
                        // Keep the combined action in view even when the last field needs scrolling.
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = description,
                                color = if (issue != null || (complete && !valid)) colors.error else colors.onSurfaceVariant,
                                style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f).padding(top = 2.dp, bottom = 6.dp + extra / 8),
                            )
                            if (suggestions.offerBoth && best != null && suggested != null && category == null && note.isEmpty()) {
                                TextButton({ useBoth(best, suggested.id) }, Modifier.widthIn(max = pairWidth).semantics {
                                    contentDescription = "Use note and category, $best, ${suggested.name}"
                                }) { Text("Use note and category") }
                            }
                        }
                        if (category == null && suggested != null) {
                            SuggestedField("Category", R.drawable.ic_category, onCategory, suggested.name,
                                { useCategory(suggested.id) }, { skipCategory = true })
                        } else EntryField("Category", category ?: "General", R.drawable.ic_category, onCategory, categoryArt)
                        EntryField("Payment", source, R.drawable.ic_wallet, onSource)
                        if (!skipNote && note.isEmpty() && suggestions.notes.isNotEmpty()) {
                            SuggestedField("Add note", R.drawable.ic_edit, onNote, best ?: "See suggestions",
                                best?.let { { useNote(it) } }, { skipNote = true })
                        } else EntryField("Add note", note, R.drawable.ic_edit, onNote)
                        EntryField("Paid for someone", plan.recipientLabel, R.drawable.ic_treat, onPeople,
                            detail = plan.recipientDetail)
                    }
                    Spacer(Modifier.height(8.dp))
                    Primary(if (compactLabel) "Save expense" else label, valid && complete && !busy, onSave)
                }
                Spacer(Modifier.height(8.dp + reclaimed))
                MoneyKeypad(navigation, { navigation = !navigation }, ::press,
                    keypadModifier, keyHeight = keyHeight)
                Spacer(Modifier.height(KeypadBottomGap))
            }
        }
    }
}

@Composable
private fun TimeIcon() {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(16.dp)) {
        val stroke = 1.6.dp.toPx()
        drawCircle(color, radius = size.width * 0.43f, style = Stroke(stroke))
        drawLine(color, center, center - Offset(0f, size.height * 0.24f), stroke, StrokeCap.Round)
        drawLine(color, center, center + Offset(size.width * 0.16f, size.height * 0.1f), stroke, StrokeCap.Round)
    }
}

@Composable
internal fun Timestamp(time: String, compact: Boolean = false, onClick: () -> Unit) {
    if (compact) {
        androidx.compose.material3.IconButton(onClick, Modifier.semantics { contentDescription = "Change date and time" }) {
            TimeIcon()
        }
        return
    }
    TextButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = "Change date and time" },
    ) {
        TimeIcon()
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
