package com.ggervzsss.gasta.app

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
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
import com.ggervzsss.gasta.app.accounts.*
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.home.ActivityRow
import com.ggervzsss.gasta.ledger.*

@Composable
fun StatementScreen(id: String, home: Dashboard, model: GastaModel, back: () -> Unit, transfer: () -> Unit, details: (String) -> Unit) {
    val account = home.position.accounts[id]
    if (account == null) {
        Page("Accounts", back) { Text("This account is no longer available.") }
        return
    }
    var dialog by rememberSaveable { mutableStateOf("") }
    val ink = remember(account) { account.ink() }
    val dark = LocalGastaColors.current.dark
    val scheme = MaterialTheme.colorScheme
    val accent = if (dark) ink.light else ink.accent
    val surface = scheme.surface
    val tint = androidx.compose.ui.graphics.lerp(surface, ink.accent, if (dark) .08f else .018f)
    val gradient = Brush.linearGradient(listOf(ink.base, ink.glow))
    var filter by rememberSaveable(id) { mutableIntStateOf(0) }
    val state = rememberLazyListState()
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
    Surface(Modifier.fillMaxSize(), color = tint, contentColor = scheme.onSurface) {
        Box(Modifier.fillMaxSize().background(gradient).systemBarsPadding()) {
            LazyColumn(Modifier.fillMaxSize().background(tint), state) {
                item {
                    CompositionLocalProvider(LocalContentColor provides Color.White) {
                        Column(Modifier.fillMaxWidth().background(gradient).then(gutter)) {
                            Top(account.name, back) {
                                IconButton({ dialog = "Settings" }) {
                                    Icon(painterResource(R.drawable.ic_more), "Account settings")
                                }
                            }
                            Row(Modifier.fillMaxWidth().padding(vertical = 22.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(if (account.archived) "Archived balance" else "Account balance",
                                        style = MaterialTheme.typography.labelLarge)
                                    Text(money(account.balance), style = MaterialTheme.typography.headlineMedium)
                                }
                                AccountCard(account, Modifier.width(100.dp))
                            }
                            if (!account.archived) {
                                HorizontalDivider(color = Color.White.copy(alpha = .25f))
                                MaterialTheme(colorScheme = scheme.copy(primary = Color.White)) {
                                    AccountActions({ dialog = it }, transfer)
                                }
                            }
                            Spacer(Modifier.height(9.dp))
                        }
                    }
                }
                item {
                    Box(Modifier.background(gradient)) {
                        Surface(Modifier.fillMaxWidth(), shape = GastaSize.sheetShape, color = tint) {
                            Column(gutter.padding(vertical = 15.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("All activity", style = MaterialTheme.typography.titleLarge)
                                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    listOf("All", "Money in", "Money out").forEachIndexed { index, label ->
                                        val selected = filter == index
                                        Column(Modifier.weight(1f).selectable(selected, role = Role.Tab) { filter = index },
                                            horizontalAlignment = Alignment.CenterHorizontally) {
                                            Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                                                Text(label, style = MaterialTheme.typography.labelLarge,
                                                    color = if (selected) accent else scheme.onSurfaceVariant)
                                            }
                                            HorizontalDivider(thickness = 2.dp, color = if (selected) accent else Color.Transparent)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                items(shown, key = { it.posted.entry.id }) { line ->
                    Column(gutter) {
                        MaterialTheme(colorScheme = scheme.copy(primary = accent)) {
                            ActivityRow(line.posted, home.position, false, account = id) { details(line.posted.entry.id) }
                        }
                        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(line.posted.entry.day, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            Text("Balance " + money(line.balanceAfter), style = MaterialTheme.typography.labelMedium)
                        }
                        HorizontalDivider(color = LocalGastaColors.current.hairline)
                    }
                }
                item {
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
    val close = { dialog = "" }
    when (dialog) {
        "Settings" -> AccountSettings(id, home, model, back, close)
        "Deposit", "Withdraw" -> AccountMovement(id, dialog, model, home, close)
    }
}
