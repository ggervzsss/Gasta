package com.ggervzsss.gasta.app.accounts

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

internal val AccountType.display get() = if (this == AccountType.Wallet) "E-wallet" else name

@Composable
fun CreateAccountPanel(
    model: GastaModel, home: Dashboard, busy: Boolean, dismiss: () -> Unit,
    created: (String) -> Unit = { dismiss() },
) {
    var kind by rememberSaveable { mutableStateOf<AccountType?>(null) }
    var institution by rememberSaveable { mutableStateOf<Institution?>(null) }
    var changing by rememberSaveable { mutableStateOf(false) }
    var bank by rememberSaveable { mutableStateOf("") }
    var wallet by rememberSaveable { mutableStateOf("") }
    var nickname by rememberSaveable { mutableStateOf("") }
    var opening by rememberSaveable { mutableStateOf("") }
    val provider = remember(kind, institution) { kind?.let { Provider(it, institution) } }
    // Keep the app’s text size when the sheet opens its own Android window.
    val density = LocalDensity.current
    val picking = provider == null || changing
    Panel("New account", dismiss, scrollKey = picking,
        stepBack = if (changing) ({ changing = false }) else null) {
        CompositionLocalProvider(LocalDensity provides density) {
            if (provider == null || changing) {
                ProviderPicker(provider) {
                    kind = it.kind
                    institution = it.institution
                    changing = false
                }
                return@CompositionLocalProvider
            }
            ProtectSheetChanges(true)
            SelectedProvider(provider) { changing = true }
            val customBank = provider.kind == AccountType.Bank
            val issuer = provider.institution?.title ?: if (customBank) bank.trim() else wallet.trim()
            if (provider.institution == null) {
                if (customBank) Input("Bank name", bank, { bank = it })
                else Input("E-wallet name", wallet, { wallet = it })
            }
            val name = runCatching {
                accountName(provider.kind, issuer, nickname).also { home.position.requireDistinctAccount(it) }
            }
            GastaField("Nickname (optional)", nickname, { nickname = it },
                preview = if (nickname.isEmpty()) {
                    if (provider.kind == AccountType.Cash) "Wallet" else "Savings"
                } else null)
            val cents = if (opening.isBlank()) 0L else opening.cents()
            GastaField("Opening balance (optional)", opening, { opening = it }, decimal = true, peso = true,
                preview = "0.00".takeIf { opening.isEmpty() },
                problem = if (cents == null || cents < 0) "Enter zero or a positive amount." else null)
            if (issuer.isNotBlank() && name.isFailure) {
                Text(name.exceptionOrNull()?.message.orEmpty(), color = MaterialTheme.colorScheme.error)
            }
            Primary("Create account", !busy && name.isSuccess && cents != null && cents >= 0) {
                val account = model.entry(OpenAccount(name.getOrThrow(), requireNotNull(cents), provider.kind, issuer))
                model.submit(home.command(add = listOf(account))) { created(account.id) }
            }
        }
    }
}

@Composable
internal fun AccountRow(account: Account, hint: String, balance: String, id: String, click: () -> Unit) {
    Surface(click, Modifier.fillMaxWidth(), color = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface) {
        Row(Modifier.heightIn(min = 73.dp).padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AccountCard(account, Modifier.accountMotion(id).width(53.dp))
            val stack = balance.length > 12 || LocalDensity.current.fontScale >= 1.3f
            Column(Modifier.weight(1f)) {
                Text(account.name, style = MaterialTheme.typography.titleMedium)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (stack) Text(balance, style = MaterialTheme.typography.titleMedium)
            }
            if (!stack) Text(balance, style = MaterialTheme.typography.titleMedium)
        }
    }
    HorizontalDivider(color = LocalGastaColors.current.hairline)
}
