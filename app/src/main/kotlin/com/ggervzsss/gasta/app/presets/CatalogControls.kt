package com.ggervzsss.gasta.app.presets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.ledger.money
import com.ggervzsss.gasta.ledger.parsePesos

internal val symbols = mapOf(
    "receipt" to R.drawable.ic_receipt, "category" to R.drawable.ic_category,
    "food" to R.drawable.ic_food, "coffee" to R.drawable.ic_coffee,
    "transport" to R.drawable.ic_transport, "shopping" to R.drawable.ic_shopping,
    "home" to R.drawable.ic_home, "health" to R.drawable.ic_health,
    "water" to R.drawable.ic_water, "education" to R.drawable.ic_education,
    "phone" to R.drawable.ic_phone, "gift" to R.drawable.ic_gift,
)

fun catalogIcon(icon: String?): Int = symbols[icon] ?: R.drawable.ic_category

internal fun Long.price(): String = money(this).removeSuffix(".00")
internal fun String.positiveCents(): Long? = try {
    parsePesos(trim()).takeIf { it > 0 }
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
    val invalid = raw.isNotBlank() && raw.positiveCents() == null
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = raw,
        onValueChange = update,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        prefix = { Text("₱") },
        shape = MaterialTheme.shapes.medium,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        singleLine = true,
        isError = invalid,
    )
    if (invalid) {
        Text("Enter a positive peso amount with up to two decimal places.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
internal fun MainButton(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) { Text(label) }
}

@Composable
internal fun Hint(message: String, modifier: Modifier = Modifier) {
    Text(
        message, modifier, style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogSheet(
    title: String,
    dismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title, style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { heading() },
                    maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                IconButton(dismiss) { Icon(painterResource(R.drawable.ic_close), "Close") }
            }
            content()
        }
    }
}

