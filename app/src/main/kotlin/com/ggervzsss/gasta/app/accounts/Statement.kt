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
import com.ggervzsss.gasta.app.activity.readSnapshot
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.ledger.*

@Composable
fun StatementScreen(
    id: String, home: Dashboard, model: GastaModel, back: () -> Unit, transfer: () -> Unit,
    details: (String) -> Unit, headerVisible: (Boolean) -> Unit = {}, initialAction: String? = null, held: () -> Unit = {},
) {
    val latest = home.position.accounts[id]
    if (latest == null) {
        Page("Accounts", back) { Text("This account is no longer available.") }
        return
    }
    var pages by rememberSaveable(home.cursor.generation, id) { mutableIntStateOf(1) }
    val snapshot = readSnapshot<Pair<List<StatementLine>, Boolean>>(home, id, limit = pages * 50) { previous ->
        val period = Period("0001-01-01", home.today, id)
        val rows = previous?.first.orEmpty().map { it.posted }.toMutableList()
        var more = previous?.second ?: true
        while (rows.size < pages * 50 && more) {
            val count = minOf(250, pages * 50 - rows.size)
            val next = model.store.nextPage(period, count + 1, rows.lastOrNull()?.pageKey())
            rows.addAll(next.take(count))
            more = next.size > count
        }
        statementLines(id, latest.balance, rows) to more
    }
    val lines = snapshot.value?.first.orEmpty()
    val more = snapshot.value?.second == true
    val account = snapshot.home.position.accounts[id] ?: latest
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
            snapshot.Status()
            LazyColumn(Modifier.fillMaxSize(), state) {
                item {
                    CompositionLocalProvider(LocalContentColor provides Color.White) {
                        Column(Modifier.fillMaxWidth().then(gutter)) {
                            Box(motion.title) {
                                Top(account.name, back) {
                                    IconButton({ settings = true }, enabled = snapshot.current) {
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
                                    AccountActions({ movement = it }, transfer, snapshot.current)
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
                                if (!account.archived) {
                                    if (home.position.held(id) > 0) Ownership(home.position, id, held)
                                    else Choice("Held funds", "Manage money for others", leading = {
                                        Illustration(R.drawable.art_shield)
                                    }, onClick = held)
                                }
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
                            ActivityRow(line.posted, snapshot.home.position, account = id, enabled = snapshot.current) { details(line.posted.entry.id) }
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
                        if (snapshot.current) {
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
