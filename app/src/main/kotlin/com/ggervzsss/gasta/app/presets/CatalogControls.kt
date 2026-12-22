package com.ggervzsss.gasta.app.presets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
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
internal fun SearchField(query: String, prompt: String, update: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    TextField(
        value = query,
        onValueChange = update,
        placeholder = { Text(prompt, style = MaterialTheme.typography.bodyMedium) },
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(19.dp)) },
        trailingIcon = if (query.isEmpty()) null else {
            {
                IconButton(onClick = { update(""); focus.clearFocus() }) {
                    Icon(painterResource(R.drawable.ic_close), "Clear search", Modifier.size(19.dp))
                }
            }
        },
        singleLine = true,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainer,
            unfocusedContainerColor = colors.surfaceContainer,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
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
