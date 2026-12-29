package com.ggervzsss.gasta.app.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.ggervzsss.gasta.app.settings.LocalPreferences
import com.ggervzsss.gasta.ledger.Account
import com.ggervzsss.gasta.ledger.Position

/** Keep the ledger untouched. New accounts follow saved ones, archived accounts stay last. */
internal fun Position.inDisplayOrder(order: List<String>): Map<String, Account> =
    (order.filter { it in accounts } + accounts.keys).distinct()
        .sortedBy { accounts.getValue(it).archived }.associateWith(accounts::getValue)

@Composable
internal fun Position.orderedAccounts(): Map<String, Account> {
    val order = LocalPreferences.current.accountOrder
    return remember(accounts, order) { inDisplayOrder(order) }
}
