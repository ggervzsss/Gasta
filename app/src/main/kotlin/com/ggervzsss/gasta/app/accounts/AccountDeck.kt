package com.ggervzsss.gasta.app.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.ledger.Account
import kotlinx.coroutines.launch

@Composable
internal fun AccountDeck(
    ids: List<String>, accounts: Map<String, Account>, current: String,
    select: (String) -> Unit, open: (String) -> Unit,
    content: @Composable (String) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val size = ids.size
    val start = if (size > 1) size * 2 else 0
    val pager = rememberPagerState(initialPage = start + ids.indexOf(current).coerceAtLeast(0)) {
        if (size > 1) size * 5 else 1
    }
    // The nearest card owns the whole summary, even during a drag that reverses.
    val visible = ids[pager.currentPage % size]
    LaunchedEffect(visible) { select(visible) }
    LaunchedEffect(pager, ids) {
        snapshotFlow { pager.settledPage }.collect { page ->
            val index = page % size
            if (size > 1 && (page < size || page >= size * 4)) pager.scrollToPage(start + index)
        }
    }
    fun change(by: Int) {
        scope.launch {
            if (!pager.isScrollInProgress) pager.animateScrollToPage(pager.currentPage + by)
        }
    }
    HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 42.dp), pageSpacing = 12.dp,
        modifier = Modifier.fillMaxWidth(), userScrollEnabled = size > 1) { index ->
        val id = ids[index % size]
        val account = accounts.getValue(id)
        val card = Modifier.accountMotion(id.takeIf { index == pager.currentPage })
        AccountCard(account, card.fillMaxWidth().clickable(role = Role.Button) {
            if (index == pager.currentPage) open(id)
            else scope.launch { pager.animateScrollToPage(index) }
        }.semantics {
            if (index != pager.currentPage) hideFromAccessibility()
            else {
                contentDescription = "Open " + account.name
                stateDescription = "Account ${index % size + 1} of $size"
            }
        })
    }
    if (size > 1) DeckControls(ids, visible, ::change)
    content(visible)
}

@Composable
private fun DeckControls(ids: List<String>, current: String, change: (Int) -> Unit) {
    val size = ids.size
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center) {
        IconButton({ change(-1) }) {
            Icon(painterResource(R.drawable.ic_chevron), "Previous account", Modifier.size(16.dp).rotate(180f))
        }
        if (size <= 9) repeat(size) { index ->
            val active = ids[index] == current
            Box(Modifier.padding(horizontal = 4.dp).size(if (active) 16.dp else 6.dp, 6.dp)
                .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape))
        } else Text("${ids.indexOf(current) + 1} of $size", style = MaterialTheme.typography.labelMedium)
        IconButton({ change(1) }) {
            Icon(painterResource(R.drawable.ic_chevron), "Next account", Modifier.size(16.dp))
        }
    }
}
