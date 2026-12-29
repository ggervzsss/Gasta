package com.ggervzsss.gasta.app.activity

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.ggervzsss.gasta.ledger.Dashboard
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private class Loaded<T>(val home: Dashboard, val query: Any?, val limit: Int, val value: T)

internal class ReadSnapshot<T>(
    val home: Dashboard, val value: T?, val current: Boolean, val failed: Boolean, val retry: () -> Unit,
) {
    @Composable
    fun Status() {
        if (failed) TextButton(retry) { Text("Couldn’t refresh · Try again") }
        else Box(Modifier.fillMaxWidth().height(2.dp)) { if (!current) PendingRead() }
    }
}

/**
 * Keep one complete view while a replacement loads. Only extend a page for
 * the same query and revision. Changing the record or restoring a backup
 * drops the previous view immediately, even if revision numbers coincide.
 */
@Composable
internal fun <T : Any> readSnapshot(
    home: Dashboard, identity: Any?, query: Any? = null, limit: Int = 0, read: suspend (T?) -> T,
): ReadSnapshot<T> {
    val head = home.cursor
    var loaded by remember(head.generation, identity) { mutableStateOf<Loaded<T>?>(null) }
    val shown = loaded
    val previous = shown?.takeIf {
        it.home.cursor.revision == head.revision && it.home.today == home.today && it.query == query
    }
    val current = previous?.limit == limit
    var failed by remember(head.generation, identity, head.revision, home.today, query, limit) { mutableStateOf(false) }
    if (!current && !failed) {
        LedgerRead(head.generation, identity, head.revision, home.today, query, limit, onDismiss = { failed = true }) {
            val result = read(previous?.value)
            currentCoroutineContext().ensureActive()
            loaded = Loaded(home, query, limit, result)
        }
    }
    return ReadSnapshot(shown?.home ?: home, shown?.value, current, failed) { failed = false }
}
