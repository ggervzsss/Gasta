package com.ggervzsss.gasta.app.design

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.ledger.money

@Composable
internal fun MoneyHero(@DrawableRes art: Int, caption: String, cents: Long) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Illustration(art, 56.dp)
        Column(Modifier.weight(1f)) {
            Text(caption, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(money(cents), style = MaterialTheme.typography.headlineMedium, fontSize = 29.sp,
                color = LocalGastaColors.current.amount)
        }
    }
}

@Composable
internal fun ActionRow(
    @DrawableRes art: Int,
    title: String,
    detail: String = "",
    value: String? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(modifier.fillMaxWidth().heightIn(min = 62.dp).clip(MaterialTheme.shapes.small)
        .clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        val stack = value != null && (value.length > 15 || LocalDensity.current.fontScale >= 1.3f)
        Illustration(art)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (stack && value != null) Text(value, style = MaterialTheme.typography.titleSmall)
        }
        if (!stack && value != null) Text(value, modifier = Modifier.widthIn(max = 132.dp), textAlign = TextAlign.End,
            style = MaterialTheme.typography.titleSmall)
        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(GastaSize.inlineIcon),
            tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun MoneyTotal(label: String, cents: Long) {
    HorizontalDivider(color = LocalGastaColors.current.hairline)
    val amount = money(cents)
    if (amount.length > 15 || LocalDensity.current.fontScale >= 1.3f) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(amount, style = MaterialTheme.typography.titleLarge, color = LocalGastaColors.current.amount)
        }
        return
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Text(amount, Modifier.weight(1.25f), textAlign = TextAlign.End,
            style = MaterialTheme.typography.titleMedium, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
            color = LocalGastaColors.current.amount)
    }
}

@Composable
internal fun OptionStrip(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().selectableGroup().background(colors.surfaceContainer, MaterialTheme.shapes.medium)
        .padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
        options.forEachIndexed { i, label ->
            val active = i == selected
            Box(Modifier.weight(1f).heightIn(min = GastaSize.touch).clip(MaterialTheme.shapes.small)
                .background(if (active) colors.surfaceContainerLowest else androidx.compose.ui.graphics.Color.Transparent)
                .selectable(active, role = Role.RadioButton) { onSelect(i) }.padding(4.dp),
                contentAlignment = Alignment.Center) {
                Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
                    color = if (active) colors.primary else colors.onSurface)
            }
        }
    }
}
