package com.ggervzsss.gasta.app.accounts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.LocalGastaColors
import com.ggervzsss.gasta.ledger.*

internal data class Provider(val kind: AccountType, val institution: Institution? = null) {
    val title = institution?.title ?: "Other ${kind.display.lowercase()}"
    val preview = institution?.let { Account(title, kind, 0, issuer = title) }
}

private fun providers(kind: AccountType) = Institution.entries.filter { it.kind == kind }
    .sortedBy { it.title.lowercase() }.map { Provider(kind, it) }

private val banks = providers(AccountType.Bank)
private val wallets = providers(AccountType.Wallet)
private val others = providers(AccountType.Cash) + Provider(AccountType.Bank) + Provider(AccountType.Wallet)

@Composable
internal fun ProviderPicker(current: Provider?, choose: (Provider) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 315.dp
        val single = maxWidth < 280.dp || LocalDensity.current.fontScale > 1.15f
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            fun columns(count: Int) = if (single) 1 else count
            val width = if (compact && !single) 44.dp else 54.dp
            ProviderGroup("Banks", banks, columns(2), width, current, choose)
            HorizontalDivider(color = LocalGastaColors.current.hairline)
            ProviderGroup("E-wallets", wallets, columns(2), width, current, choose)
            HorizontalDivider(color = LocalGastaColors.current.hairline)
            ProviderGroup("Cash and others", others, columns(3), width, current, choose)
        }
    }
}

@Composable
private fun ProviderGroup(
    heading: String, items: List<Provider>, columns: Int, width: Dp,
    current: Provider?, choose: (Provider) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val stacked = columns == 3
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(heading, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        items.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { provider ->
                    val chosen = provider == current
                    Surface(
                        onClick = { choose(provider) },
                        modifier = Modifier.weight(1f).fillMaxHeight().semantics { selected = chosen },
                        shape = MaterialTheme.shapes.small,
                        color = if (chosen) LocalGastaColors.current.field else colors.surfaceContainerLowest,
                        contentColor = colors.onSurface,
                        border = BorderStroke(1.dp, if (chosen) colors.primary else colors.outlineVariant),
                    ) {
                        if (stacked) {
                            Column(Modifier.padding(horizontal = 2.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
                                ProviderArt(provider, width)
                                Text(provider.title, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            Row(Modifier.heightIn(min = 54.dp).padding(7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ProviderArt(provider, width)
                                Text(provider.title, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
                if (row.size < columns) Spacer(Modifier.weight((columns - row.size).toFloat()))
            }
        }
    }
}

@Composable
private fun ProviderArt(provider: Provider, width: Dp) {
    val account = provider.preview
    val size = Modifier.size(width, width * (200f / 316f))
    if (account != null) AccountCard(account, size)
    else Surface(
        size, shape = MaterialTheme.shapes.extraSmall,
        color = LocalGastaColors.current.field, border = BorderStroke(1.dp, LocalGastaColors.current.fieldEdge),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_plus), null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
internal fun SelectedProvider(provider: Provider, change: () -> Unit) {
    val large = LocalDensity.current.fontScale >= 1.3f
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ProviderArt(provider, if (large) 48.dp else 84.dp)
        Column(Modifier.weight(1f)) {
            Text(provider.title, style = MaterialTheme.typography.titleMedium)
            if (provider.institution != null && provider.kind != AccountType.Cash) {
                Text(provider.kind.display, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TextButton(change) { Text("Change") }
    }
    HorizontalDivider(color = LocalGastaColors.current.hairline)
}
