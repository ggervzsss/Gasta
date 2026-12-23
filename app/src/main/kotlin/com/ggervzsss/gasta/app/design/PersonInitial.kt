package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/** Decorative beside a person's full name. Keep supplementary Unicode characters intact. */
@Composable
internal fun PersonInitial(name: String, highlighted: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.size(38.dp).clearAndSetSemantics {}, shape = CircleShape,
        color = if (highlighted) colors.primary else colors.surfaceContainer,
        contentColor = if (highlighted) colors.onPrimary else colors.primary) {
        Box(contentAlignment = Alignment.Center) {
            val trimmed = name.trim()
            if (trimmed.isNotEmpty()) {
                Text(trimmed.substring(0, trimmed.offsetByCodePoints(0, 1)).uppercase(),
                    style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
        }
    }
}
