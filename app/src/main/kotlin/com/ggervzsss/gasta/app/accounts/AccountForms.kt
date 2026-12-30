package com.ggervzsss.gasta.app.accounts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

internal val AccountType.display get() = if (this == AccountType.Wallet) "E-wallet" else name

private enum class Picker { Type, Institution }

@Composable
fun CreateAccountPanel(
    model: GastaModel, home: Dashboard, busy: Boolean, dismiss: () -> Unit,
    created: (String) -> Unit = { dismiss() },
) {
    var kind by rememberSaveable { mutableStateOf(AccountType.Cash) }
    var institution by rememberSaveable { mutableStateOf<Institution?>(null) }
    var other by rememberSaveable { mutableStateOf(false) }
    var custom by rememberSaveable { mutableStateOf("") }
    var nickname by rememberSaveable { mutableStateOf("") }
    var opening by rememberSaveable { mutableStateOf("") }
    var picking by rememberSaveable { mutableStateOf<Picker?>(null) }
    val cash = kind == AccountType.Cash
    val issuer = if (cash) Institution.Cash.title else if (other) custom.trim() else institution?.title.orEmpty()
    val name = runCatching {
        accountName(kind, issuer, nickname).also { home.position.requireDistinctAccount(it) }
    }
    Panel("New account", dismiss) {
        ProtectSheetChanges(kind != AccountType.Cash || custom.isNotEmpty() ||
            nickname.isNotEmpty() || opening.isNotEmpty())
        Selector("Account type", kind.display) { picking = Picker.Type }
        if (!cash) {
            val title = kind.display
            val placeholder = if (kind == AccountType.Bank) "Choose a bank" else "Choose an e-wallet"
            val value = if (other) "Other ${kind.display.lowercase()}" else institution?.title ?: placeholder
            Selector(title, value, if (issuer.isNotEmpty()) Account(issuer, kind, 0, issuer = issuer) else null) {
                picking = Picker.Institution
            }
            if (other) Input("Institution", custom, { custom = it })
        }
        Input("Nickname (optional)", nickname, { nickname = it })
        val cents = if (opening.isBlank()) 0L else opening.cents()
        GastaField("Opening balance (₱)", opening, { opening = it }, decimal = true,
            problem = if (cents == null || cents < 0) "Enter zero or a positive amount." else null)
        if (issuer.isNotBlank() && name.isFailure) Text(name.exceptionOrNull()?.message.orEmpty(), color = MaterialTheme.colorScheme.error)
        Primary("Create account", !busy && name.isSuccess && cents != null && cents >= 0) {
            val account = model.entry(OpenAccount(name.getOrThrow(), requireNotNull(cents), kind, issuer))
            model.submit(home.command(add = listOf(account))) { created(account.id) }
        }
    }
    if (picking != null) Panel(if (picking == Picker.Type) "Account type" else kind.display, { picking = null }) {
        val finish = sheetFinish()
        if (picking == Picker.Type) {
            listOf(AccountType.Bank, AccountType.Wallet, AccountType.Cash).forEach { entry ->
                Choice(entry.display, selected = kind == entry) {
                    finish {
                        if (kind != entry) {
                            kind = entry
                            institution = null
                            other = false
                            custom = ""
                        }
                        picking = null
                    }
                }
            }
        } else {
            Institution.entries.filter { it.kind == kind }.sortedBy { it.title.lowercase() }.forEach { entry ->
                val provider = Account(entry.title, kind, 0, issuer = entry.title)
                AccountRow(provider, entry.fullName ?: kind.display, balance = null) {
                    finish {
                        institution = entry
                        other = false
                        picking = null
                    }
                }
            }
            Choice("Other ${kind.display.lowercase()}", "Use the institution’s name", other) {
                finish {
                    institution = null
                    other = true
                    picking = null
                }
            }
        }
    }
}

@Composable
private fun Selector(label: String, text: String, preview: Account? = null, click: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Surface(click, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
            color = LocalGastaColors.current.field, contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, LocalGastaColors.current.fieldEdge)) {
            Row(Modifier.heightIn(min = 50.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (preview != null) AccountPreview(preview)
                Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(GastaSize.inlineIcon).rotate(90f))
            }
        }
    }
}

@Composable
internal fun AccountRow(account: Account, hint: String, balance: String?, id: String? = null, click: () -> Unit) {
    Surface(click, Modifier.fillMaxWidth(), color = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface) {
        Row(Modifier.heightIn(min = 73.dp).padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AccountCard(account, Modifier.accountMotion(id).width(53.dp))
            val stack = balance != null && (balance.length > 12 || androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f)
            Column(Modifier.weight(1f)) {
                Text(account.name, style = MaterialTheme.typography.titleMedium)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (stack) Text(requireNotNull(balance), style = MaterialTheme.typography.titleMedium)
            }
            if (!stack && balance != null) Text(balance, style = MaterialTheme.typography.titleMedium)
        }
    }
    HorizontalDivider(color = LocalGastaColors.current.hairline)
}
