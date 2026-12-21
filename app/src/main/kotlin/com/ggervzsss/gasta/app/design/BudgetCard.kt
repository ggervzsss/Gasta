package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ggervzsss.gasta.app.R

@Composable
fun BudgetCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalBudgetColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.card,
        contentColor = colors.onCard,
    ) {
        Column(
            modifier = Modifier.engraving(colors).padding(12.dp),
            content = content,
        )
    }
}

// Draw one cached set of curves twice, with an offset highlight. Keep the amount area quiet.
private fun Modifier.engraving(colors: BudgetColors) = drawWithCache {
    val w = size.width
    val h = size.height.coerceAtMost(204.dp.toPx())
    val lines = Path().apply {
        repeat(29) { index ->
            val phase = index / 28f
            moveTo(0.12f * w, (0.85f + 0.16f * phase) * h)
            cubicTo(
                0.44f * w, (0.85f - 0.66f * phase) * h,
                0.61f * w, (0.14f + 0.79f * phase) * h,
                0.87f * w, (0.14f + 0.28f * phase) * h,
            )
            cubicTo(
                1.13f * w, (0.14f - 0.23f * phase) * h,
                1.07f * w, (0.22f + 0.16f * phase) * h,
                1.16f * w, 0.03f * h,
            )
        }
    }
    fun ink(color: Color) = Brush.horizontalGradient(
        0.2f to color.copy(alpha = 0f),
        0.43f to color.copy(alpha = 0.016f),
        0.78f to color.copy(alpha = 0.24f),
    )
    val stroke = Stroke(0.78.dp.toPx())
    val shadow = ink(colors.shadowLine)
    val highlight = ink(colors.highlightLine)
    onDrawBehind {
        drawPath(lines, shadow, style = stroke)
        translate(top = -h * 0.094f) { drawPath(lines, highlight, style = stroke) }
    }
}

/** Pass the already formatted or masked text. Never expose a second, unmasked value to semantics. */
@Composable
fun BudgetAmount(text: String, modifier: Modifier = Modifier) {
    val amount = remember(text) {
        buildAnnotatedString {
            append(text)
            val separator = text.lastIndexOf('.')
            if (separator > 0 && separator == text.length - 3) {
                addStyle(SpanStyle(fontSize = 0.76.em), separator, text.length)
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        val style = MaterialTheme.typography.displayMedium
        val measurer = rememberTextMeasurer()
        // At very large font scales a long value needs wrapping, even at the smallest type.
        val minimum = 18.sp
        val fitsOneLine = measurer.measure(
            text = amount,
            style = style.copy(fontSize = minimum),
            softWrap = false,
        ).size.width <= constraints.maxWidth
        Text(
            text = amount,
            style = style,
            fontSize = if (fitsOneLine) style.fontSize else minimum,
            autoSize = if (fitsOneLine) TextAutoSize.StepBased(minimum, style.fontSize, 1.sp) else null,
            maxLines = if (fitsOneLine) 1 else Int.MAX_VALUE,
        )
    }
}

@Composable
fun BudgetActions(
    onAdd: () -> Unit,
    onDecrease: () -> Unit,
    onTransfer: () -> Unit,
    canDecrease: Boolean = true,
    canTransfer: Boolean = true,
) {
    val add = stringResource(R.string.budget_add)
    val decrease = stringResource(R.string.budget_decrease)
    val transfer = stringResource(R.string.budget_transfer)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale
        val compact = maxWidth / scale < 285.dp
        if (maxWidth / scale < 214.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                BudgetAction(add, R.drawable.ic_plus, RoundedCornerShape(24.dp, 24.dp, 6.dp, 6.dp),
                    Modifier.fillMaxWidth(), true, true, onAdd)
                BudgetAction(decrease, R.drawable.ic_minus, RoundedCornerShape(6.dp),
                    Modifier.fillMaxWidth(), true, canDecrease, onDecrease)
                BudgetAction(transfer, R.drawable.ic_transfer, RoundedCornerShape(6.dp, 6.dp, 24.dp, 24.dp),
                    Modifier.fillMaxWidth(), true, canTransfer, onTransfer)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                BudgetAction(add, R.drawable.ic_plus, RoundedCornerShape(24.dp, 6.dp, 6.dp, 24.dp),
                    Modifier.weight(0.83f), !compact, true, onAdd)
                BudgetAction(decrease, R.drawable.ic_minus, RoundedCornerShape(6.dp),
                    Modifier.weight(1.17f), !compact, canDecrease, onDecrease)
                BudgetAction(transfer, R.drawable.ic_transfer, RoundedCornerShape(6.dp, 24.dp, 24.dp, 6.dp),
                    Modifier.weight(1.06f), !compact, canTransfer, onTransfer)
            }
        }
    }
}

@Composable
private fun BudgetAction(
    title: String,
    icon: Int,
    shape: Shape,
    modifier: Modifier,
    showIcon: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalBudgetColors.current
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp).semantics { role = Role.Button },
        shape = shape,
        color = colors.action,
        contentColor = colors.onCard.copy(alpha = if (enabled) 1f else 0.48f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        ) {
            if (showIcon) Icon(painterResource(icon), null, Modifier.size(16.dp))
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
    }
}
