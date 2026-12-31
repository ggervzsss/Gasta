package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.background
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.ggervzsss.gasta.app.settings.Cards

@Composable
fun BudgetCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dark = LocalGastaColors.current.dark
    Surface(
        modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
        color = Color.Transparent, contentColor = colors.onSurface,
        shadowElevation = if (dark || LocalPalette.current.cards != Cards.Adaptive) 0.dp else 5.dp,
    ) {
        Column(
            Modifier.glassPanel(dark, GastaSize.cardRadius).padding(top = 10.dp, bottom = 4.dp),
            content = content,
        )
    }
}

@Composable
fun BudgetAmount(text: String, modifier: Modifier = Modifier) {
    val amount = remember(text) {
        buildAnnotatedString {
            append(text)
            val separator = text.lastIndexOf('.')
            if (separator > 0 && separator == text.length - 3) {
                addStyle(SpanStyle(fontSize = 0.72.em), separator, text.length)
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
            color = LocalGastaColors.current.amount,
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
    val dark = LocalGastaColors.current.dark
    HorizontalDivider(color = if (dark) Color(0x24A0BDD3) else Color(0x33629FDB))
    BoxWithConstraints(Modifier.fillMaxWidth()
        .background(if (dark) Color.Transparent else Color(0x59FFFFFF)).padding(horizontal = 14.dp)) {
        val width = maxWidth / LocalDensity.current.fontScale
        if (width < 224.dp) {
            Column {
                BudgetAction(add, R.drawable.ic_plus, Modifier.fillMaxWidth(), true, true, onAdd)
                BudgetAction(decrease, R.drawable.ic_minus, Modifier.fillMaxWidth(), true, canDecrease, onDecrease)
                BudgetAction(transfer, R.drawable.ic_transfer, Modifier.fillMaxWidth(), true, canTransfer, onTransfer)
            }
        } else {
            val icons = width >= 303.dp
            Row(Modifier.fillMaxWidth()) {
                BudgetAction(add, R.drawable.ic_plus, Modifier.weight(.85f), icons, true, onAdd, Alignment.Start)
                BudgetAction(decrease, R.drawable.ic_minus, Modifier.weight(1.2f), icons, canDecrease, onDecrease)
                BudgetAction(transfer, R.drawable.ic_transfer, Modifier.weight(1.08f), icons, canTransfer, onTransfer, Alignment.End)
            }
        }
    }
}

@Composable
private fun BudgetAction(
    title: String,
    icon: Int,
    modifier: Modifier,
    showIcon: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    alignment: Alignment.Horizontal = Alignment.CenterHorizontally,
) {
    Surface(
        onClick = onClick, enabled = enabled,
        modifier = modifier.heightIn(min = 56.dp).semantics { role = Role.Button },
        shape = MaterialTheme.shapes.small, color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else .5f),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp, alignment),
        ) {
            if (showIcon) Icon(painterResource(icon), null, Modifier.size(GastaSize.inlineIcon))
            Text(title, style = MaterialTheme.typography.labelMedium, fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}
