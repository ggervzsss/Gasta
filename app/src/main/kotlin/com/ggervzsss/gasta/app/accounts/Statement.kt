package com.ggervzsss.gasta.app.accounts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.ActivityRow
import com.ggervzsss.gasta.app.activity.LedgerRead
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.ledger.*

@Composable
fun StatementScreen(
    id: String, home: Dashboard, model: GastaModel, back: () -> Unit, transfer: () -> Unit,
    details: (String) -> Unit, headerVisible: (Boolean) -> Unit = {}, initialAction: String? = null,
) {
    val account = home.position.accounts[id]
    if (account == null) {
        Page("Accounts", back) { Text("This account is no longer available.") }
        return
    }
    var movement by rememberSaveable { mutableStateOf(AccountAction.entries.find { it.name == initialAction }) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val ink = remember(account) { account.ink() }
    val dark = LocalGastaColors.current.dark
    val scheme = MaterialTheme.colorScheme
    val accent = if (dark) ink.light else ink.accent
    val surface = scheme.surface
    val tint = androidx.compose.ui.graphics.lerp(surface, ink.accent, if (dark) .08f else .018f)
    val gradient = Brush.horizontalGradient(listOf(ink.base, ink.glow))
    var filter by rememberSaveable(id) { mutableIntStateOf(0) }
    val state = rememberLazyListState()
    val motion = statementMotion(id)
    val atHeader by remember(state, motion) { derivedStateOf { state.firstVisibleItemIndex == 0 && motion.bankBar } }
    // Drop the temporary row layers once the list is ready to scroll.
    val settled by remember(motion) { derivedStateOf { motion.settled } }
    val activity = if (settled) Modifier else motion.activity
    if (atHeader) DisposableEffect(Unit) {
        headerVisible(true)
        onDispose { headerVisible(false) }
    }
    var pages by rememberSaveable(id) { mutableIntStateOf(1) }
    var loadedRevision by remember(id) { mutableLongStateOf(-1L) }
    var lines by remember(home.cursor.generation, id) { mutableStateOf<List<StatementLine>>(emptyList()) }
    var more by remember(home.cursor.revision, id) { mutableStateOf(true) }
    var loading by remember(home.cursor.revision, id) { mutableStateOf(true) }
    LedgerRead(home.cursor.revision, pages, id, home.today) {
        loading = true
        val period = Period("0001-01-01", home.today, id)
        val previous = lines.takeIf { loadedRevision == home.cursor.revision }.orEmpty()
        val rows = previous.map { it.posted }.toMutableList()
        while (rows.size < pages * 50 && more) {
            val count = minOf(250, pages * 50 - rows.size)
            val next = model.store.read(period, count + 1, rows.size)
            rows.addAll(next.take(count))
            more = next.size > count
        }
        lines = statementLines(id, account.balance, rows)
        loadedRevision = home.cursor.revision
        loading = false
    }
    val shown = remember(lines, filter) {
        when (filter) {
            1 -> lines.filter { it.delta > 0 }
            2 -> lines.filter { it.delta < 0 }
            else -> lines
        }
    }
    val gutter = Modifier.padding(horizontal = GastaSize.gutter)
    val background = with(motion) { Modifier.fillMaxSize().statementBackground(state, tint, gradient) }
    Surface(background, color = Color.Transparent, contentColor = scheme.onSurface) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            LazyColumn(Modifier.fillMaxSize(), state) {
                item {
                    CompositionLocalProvider(LocalContentColor provides Color.White) {
                        Column(Modifier.fillMaxWidth().then(gutter)) {
                            Box(motion.title) {
                                Top(account.name, back) {
                                    IconButton({ settings = true }) {
                                        Icon(painterResource(R.drawable.ic_more), "Account settings")
                                    }
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(vertical = 22.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(Modifier.weight(1f).then(motion.balance)) {
                                    Text(if (account.archived) "Archived balance" else "Account balance",
                                        style = MaterialTheme.typography.labelLarge)
                                    Text(money(account.balance), style = MaterialTheme.typography.headlineMedium)
                                }
                                AccountCard(account, Modifier.accountMotion(id, statement = true).width(100.dp))
                            }
                            if (!account.archived) Column(motion.actions.guide(Tour.Account)) {
                                HorizontalDivider(color = Color.White.copy(alpha = .25f))
                                MaterialTheme(colorScheme = scheme.copy(primary = Color.White)) {
                                    AccountActions({ movement = it }, transfer)
                                }
                            }
                            Spacer(Modifier.height(9.dp))
                        }
                    }
                }
                item {
                    Box(activity) {
                        Surface(Modifier.fillMaxWidth(), shape = GastaSize.sheetShape, color = tint) {
                            Column(gutter.padding(vertical = 15.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("All activity", style = MaterialTheme.typography.titleLarge)
                                UnderlinedTabs(listOf("All", "Money in", "Money out"), filter, accent = accent) {
                                    filter = it
                                }
                            }
                        }
                    }
                }
                items(shown, key = { it.posted.entry.id }) { line ->
                    Column(activity.then(gutter)) {
                        MaterialTheme(colorScheme = scheme.copy(primary = accent)) {
                            ActivityRow(line.posted, home.position, account = id) { details(line.posted.entry.id) }
                        }
                        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(line.posted.entry.day.displayDate(), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            Text("Balance " + money(line.balanceAfter), style = MaterialTheme.typography.labelMedium)
                        }
                        HorizontalDivider(color = LocalGastaColors.current.hairline)
                    }
                }
                item {
                    Column(activity) {
                        if (loading) LoadingStatus("Loading statement", gutter)
                        else {
                            if (shown.isEmpty()) Text(if (more) "No matches in these entries." else "No matching activity.", gutter)
                            if (more) TextButton({ pages++ }, gutter) { Text("Earlier activity") }
                        }
                        Spacer(Modifier.height(20.dp))
                    }
                }
            }
        }
    }
    if (settings) AccountSettings(id, home, model, back) { settings = false }
    else movement?.let { AccountMovement(id, it, model, home) { movement = null } }
}
