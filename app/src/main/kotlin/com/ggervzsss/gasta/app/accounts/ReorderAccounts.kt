package com.ggervzsss.gasta.app.accounts

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.ggervzsss.gasta.app.design.ReorderSheet
import com.ggervzsss.gasta.ledger.Account

@Composable
internal fun ReorderAccounts(
    ordered: List<String>, accounts: Map<String, Account>, close: () -> Unit, save: (List<String>) -> Unit,
) {
    ReorderSheet("Reorder accounts", ordered, close, save, { accounts.getValue(it).name },
        boundary = ordered.count { !accounts.getValue(it).archived }) { id ->
        val account = accounts.getValue(id)
        AccountPreview(account)
        Column(Modifier.weight(1f)) {
            Text(account.name, style = MaterialTheme.typography.titleSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (account.archived) "Archived" else account.kind.display,
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
