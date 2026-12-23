package com.ggervzsss.gasta.app.accounts

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun AccountSettings(
    id: String, home: Dashboard, model: GastaModel, back: () -> Unit, close: () -> Unit,
) {
    val account = home.position.accounts[id] ?: return
    val busy by model.busy.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf("Account settings") }
    val root = { page = "Account settings" }
    if (page == "Interest") {
        InterestPanel(id, account, home, model, root)
        return
    }
    val archive = if (account.archived) "Restore account" else "Archive account"
    Panel(page, if (page == "Account settings") close else root) {
        Line(account.name, money(account.balance))
        when (page) {
            "Edit nickname" -> {
                var raw by rememberSaveable { mutableStateOf(account.nickname) }
                val issuer = account.issuer
                if (issuer != null) Line(account.kind.display, issuer)
                Input(if (issuer == null) "Account name" else "Nickname (optional)", raw, { raw = it })
                val name = runCatching {
                    val display = account.renamed(raw)
                    require(display.isNotEmpty()) { "Enter an account name." }
                    home.position.requireDistinctAccount(display, id)
                    display
                }
                name.exceptionOrNull()?.let { Text(it.message.orEmpty(), color = MaterialTheme.colorScheme.error) }
                Primary("Save nickname", name.isSuccess && name.getOrNull() != account.name && !busy) {
                    val change = UpdateAccount(id, name.getOrThrow(), account.archived)
                    model.submit(home.command(add = listOf(model.entry(change))), close)
                }
            }
            "Remove unused account" -> RemovalReview(id, account, home, model, busy, back, root)
            archive -> {
                Text(if (account.archived) "Make this account available for new transactions again. Review any paused interest estimates separately."
                    else "Keep its balance and history. This hides the account from funding choices and pauses interest estimates.")
                Primary(archive, !busy) {
                    val change = UpdateAccount(id, account.name, !account.archived)
                    model.submit(home.command(add = listOf(model.entry(change))), close)
                }
            }
            else -> {
                Choice("Edit nickname") { page = "Edit nickname" }
                if (!account.archived) Choice("Interest", when (account.interest?.enabled) {
                    true -> "Review estimates and bank credits"
                    false -> "Estimates paused"
                    null -> "Set up estimates"
                }) { page = "Interest" }
                Choice(archive, "Keep the balance and history") { page = archive }
                TextButton({ page = "Remove unused account" }) {
                    Text("Remove unused account", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun RemovalReview(
    id: String, account: Account, home: Dashboard, model: GastaModel, busy: Boolean,
    back: () -> Unit, cancel: () -> Unit,
) {
    val command = remember(home.cursor.revision, home.today, id) {
        home.command(remove = listOf(id), reason = "Remove unused account")
    }
    var checked by remember(command) { mutableStateOf(false) }
    var issue by remember(command) { mutableStateOf<String?>(null) }
    LedgerRead(command) {
        val rows = model.store.read(Period("0001-01-01", home.today, id), 2)
        issue = account.removalBlocker(rows.any { it.entry.id != id })
        if (issue == null) try {
            // A rename, archive or zero-value reconciliation can reference
            // this opening without appearing as an account movement.
            model.store.preview(command)
        } catch (_: IllegalArgumentException) {
            issue = "Account changes or linked records still refer to this opening. Keep its statement by archiving it."
        }
        checked = true
    }
    when {
        !checked -> LoadingStatus("Checking account history")
        issue != null -> Text(requireNotNull(issue))
        else -> {
            Text("This account has no balance or linked activity. Remove it from your accounts?")
            Primary("Confirm removal", !busy) { model.submit(command, back) }
        }
    }
    TextButton(cancel) { Text("Keep account") }
}
