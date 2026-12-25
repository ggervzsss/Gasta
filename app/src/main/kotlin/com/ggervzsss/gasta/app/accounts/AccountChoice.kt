package com.ggervzsss.gasta.app.accounts

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.design.Choice
import com.ggervzsss.gasta.app.design.GastaField
import com.ggervzsss.gasta.ledger.Account

@Composable
internal fun AccountPreview(account: Account) {
    AccountCard(account, Modifier.width(48.dp))
}

@Composable
internal fun AccountChoice(account: Account, detail: String = "", selected: Boolean, choose: () -> Unit) {
    Choice(account.name, detail, selected, leading = { AccountPreview(account) }, onClick = choose)
}

@Composable
internal fun SourceAmount(account: Account?, label: String, value: String, change: (String) -> Unit) {
    GastaField(label, value, change, decimal = true, labelIcon = if (account == null) null else {
        { AccountCard(account, Modifier.width(36.dp)) }
    })
}
