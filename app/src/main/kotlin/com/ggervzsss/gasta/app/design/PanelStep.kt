package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** A child supplies its own Back action. The caller keeps a single Show
 * call site so the modal, drag handle and dismissal guard survive the step. */
internal class PanelStep(
    val title: String, val back: (() -> Unit)? = null, val details: Boolean = false,
    val scrollKey: Any = title, val lazy: Boolean = false,
    val action: (@Composable () -> Unit)? = null,
    val content: @Composable ColumnScope.() -> Unit,
) {
    @Composable
    fun Show(close: () -> Unit) {
        GastaSheet(title, close, details, back, stepKey = scrollKey, action = action) {
            if (lazy) content() else PanelBody(scrollKey, content)
        }
    }
}

@Composable
internal fun PanelBody(scrollKey: Any?, content: @Composable ColumnScope.() -> Unit) {
    // Only the scroll positions survive. Restoring all child state would
    // bring back discarded edits when a step is opened a second time.
    val scroll = if (scrollKey == null) rememberScrollState() else {
        val positions = remember { mutableMapOf<Any, ScrollState>() }
        positions.getOrPut(scrollKey) { ScrollState(0) }
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
    )
}
