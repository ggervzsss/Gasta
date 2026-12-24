package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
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

@Composable
internal fun SearchField(query: String, prompt: String, update: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val theme = LocalGastaColors.current
    TextField(
        value = query,
        onValueChange = update,
        placeholder = { Text(prompt, style = MaterialTheme.typography.bodyMedium) },
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.fieldEdge, MaterialTheme.shapes.medium),
        shape = MaterialTheme.shapes.medium,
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
            focusedContainerColor = theme.field,
            unfocusedContainerColor = theme.field,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}
