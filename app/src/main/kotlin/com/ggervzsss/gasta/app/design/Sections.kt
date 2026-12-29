package com.ggervzsss.gasta.app.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.ledger.money

@Composable
internal fun UnderlinedTabs(
    labels: List<String>, active: Int, amounts: List<Long>? = null,
    icons: List<Int>? = null, accent: Color = MaterialTheme.colorScheme.primary, change: (Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val compact = labels.size >= 5
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scroll = compact && (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.07f ||
            maxWidth < 310.dp)
        val container = if (scroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth()
        // Use measured widths, including the scrollable layout for larger type.
        val widths = remember(labels.size) { mutableStateMapOf<Int, Int>() }
        val position by animateFloatAsState(active.toFloat(), tween(GastaMotion.Tab), label = "Tab underline")
        val rule = LocalGastaColors.current.hairline
        Row(container.selectableGroup().drawBehind {
            val bottom = size.height
            drawRect(rule, Offset(0f, bottom - 1.dp.toPx()), Size(size.width, 1.dp.toPx()))
            if (widths.size == labels.size && labels.isNotEmpty()) {
                val at = position.coerceIn(0f, labels.lastIndex.toFloat())
                val index = at.toInt()
                val start = (0 until index).sumOf { widths.getValue(it) }
                val width = widths.getValue(index)
                val x = start + width * (at - index)
                val span = width + ((widths[index + 1] ?: width) - width) * (at - index)
                val left = if (layoutDirection == LayoutDirection.Ltr) x else size.width - x - span
                drawRect(accent, Offset(left, bottom - 3.dp.toPx()), Size(span, 3.dp.toPx()))
            }
        }, verticalAlignment = Alignment.Bottom) {
            labels.forEachIndexed { i, label ->
                val selected = i == active
                val color = if (selected) accent else colors.onSurfaceVariant
                val width = when {
                    scroll -> Modifier.width(IntrinsicSize.Max).widthIn(min = 88.dp)
                    compact -> Modifier.weight(label.length.coerceAtLeast(6).toFloat())
                    else -> Modifier.weight(1f)
                }
                val reveal = if (scroll && selected) {
                    val requester = remember { BringIntoViewRequester() }
                    LaunchedEffect(active, this@BoxWithConstraints.maxWidth, widths[i]) { requester.bringIntoView() }
                    Modifier.bringIntoViewRequester(requester)
                } else Modifier
                Column(width.then(reveal).onSizeChanged { widths[i] = it.width }.selectable(selected, role = Role.Tab, onClick = { change(i) }),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.heightIn(min = 48.dp).padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (icons != null) Icon(painterResource(icons[i]), null, Modifier.size(GastaSize.inlineIcon), tint = color)
                            Text(label, color = color, textAlign = TextAlign.Center,
                                style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge)
                        }
                        if (amounts != null) Text(money(amounts[i]), color = if (selected) color else colors.onSurface,
                            textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(3.dp))
                }
            }
        }
    }
}

@Composable
internal fun AmountProgress(paid: Long, total: Long) {
    val colors = MaterialTheme.colorScheme
    val fraction = if (total <= 0L) 0f else (paid.toDouble() / total).toFloat().coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.small).background(colors.surfaceContainer)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(colors.primary))
    }
}

@Composable
internal fun ArchiveLink(label: String, onClick: () -> Unit) {
    TextButton(onClick, Modifier.fillMaxWidth()) {
        Icon(painterResource(com.ggervzsss.gasta.app.R.drawable.ic_archive), null, Modifier.size(GastaSize.inlineIcon))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}
