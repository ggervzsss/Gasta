package com.ggervzsss.gasta.app.presets

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.GastaField
import com.ggervzsss.gasta.app.design.catalogArt
import com.ggervzsss.gasta.ledger.money
import com.ggervzsss.gasta.ledger.parsePesos

internal fun catalogIcon(icon: String?): Int = catalogArt[icon] ?: R.drawable.art_receipt

internal fun Long.price(): String = money(this).removeSuffix(".00")
internal fun String.positiveCents(): Long? = try {
    parsePesos(trim()).takeIf { it > 0 }
} catch (_: ArithmeticException) {
    null
} catch (_: IllegalArgumentException) {
    null
}

@Composable
internal fun PriceField(label: String, raw: String, update: (String) -> Unit) {
    GastaField(label, raw, update, decimal = true, peso = true,
        problem = if (raw.isNotBlank() && raw.positiveCents() == null)
            "Enter a positive peso amount with up to two decimal places." else null)
}

@Composable
internal fun Hint(message: String, modifier: Modifier = Modifier) {
    Text(
        message, modifier, style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
