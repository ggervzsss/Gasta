package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.ledger.money

@Composable
internal fun UnderlinedTabs(labels: List<String>, active: Int, amounts: List<Long>? = null, change: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.Bottom) {
        labels.forEachIndexed { i, label ->
            val selected = i == active
            val color = if (selected) colors.primary else colors.onSurfaceVariant
            Column(Modifier.weight(1f).selectable(selected, role = Role.Tab, onClick = { change(i) }),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.heightIn(min = 48.dp).padding(vertical = 10.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, color = color, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
                    if (amounts != null) Text(money(amounts[i]), color = if (selected) color else colors.onSurface,
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(thickness = if (selected) 3.dp else 1.dp,
                    color = if (selected) colors.primary else LocalGastaColors.current.hairline)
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
