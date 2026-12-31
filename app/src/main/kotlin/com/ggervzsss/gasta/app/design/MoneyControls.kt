package com.ggervzsss.gasta.app.design

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
        Illustration(art, size = 56.dp)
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
    valueColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).clip(MaterialTheme.shapes.small)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        val stack = value != null && (value.length > 15 || LocalDensity.current.fontScale >= 1.3f)
        Illustration(art)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (stack) Text(value, color = valueColor, style = MaterialTheme.typography.titleSmall)
        }
        if (!stack && value != null) Text(value, color = valueColor, modifier = Modifier.widthIn(max = 132.dp), textAlign = TextAlign.End,
            style = MaterialTheme.typography.titleSmall)
        Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(GastaSize.inlineIcon),
            tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun MoneyTotal(label: String, cents: Long?) {
    HorizontalDivider(color = LocalGastaColors.current.hairline)
    val amount = cents?.let(::money) ?: "—"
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
internal fun OptionStrip(options: List<String>, selected: Int, suggested: Int = -1, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = LocalGastaColors.current.dark
    val track = if (dark) colors.surfaceContainer else Color(0xFFE3EFFD)
    val thumb = if (dark) colors.surfaceContainerLow else colors.surfaceContainerLowest
    // Custom amounts and mixed roles have no thumb. Start a new animation
    // only after a valid selection has been drawn inside this track.
    val selection = if (selected in options.indices)
        animateFloatAsState(selected.toFloat(), tween(if (LocalReducedMotion.current) 0 else GastaMotion.Tab), label = "Selected option") else null
    val shape = MaterialTheme.shapes.small
    Row(Modifier.fillMaxWidth().selectableGroup().background(track, MaterialTheme.shapes.medium)
        .padding(3.dp).drawBehind {
            val position = selection?.value ?: return@drawBehind
            val width = size.width / options.size
            val x = if (layoutDirection == LayoutDirection.Ltr) position else options.lastIndex - position
            translate(left = x * width) {
                drawOutline(shape.createOutline(Size(width, size.height), layoutDirection, this), thumb)
            }
        }, verticalAlignment = Alignment.CenterVertically) {
        options.forEachIndexed { i, label ->
            val active = i == selected
            Box(Modifier.weight(1f).heightIn(min = GastaSize.touch).clip(MaterialTheme.shapes.small)
                .selectable(active, role = Role.RadioButton) { onSelect(i) }.padding(4.dp),
                contentAlignment = Alignment.Center) {
                if (i == suggested) {
                    Box(Modifier.align(Alignment.BottomCenter).width(18.dp).height(2.dp).background(colors.primary)
                        .semantics { contentDescription = "Frequently used" })
                }
                Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (active) LocalGastaColors.current.amount else colors.onSurface)
            }
        }
    }
}
