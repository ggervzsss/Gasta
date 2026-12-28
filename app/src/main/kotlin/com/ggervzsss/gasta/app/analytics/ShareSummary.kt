package com.ggervzsss.gasta.app.analytics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun ShareSummary(totals: PeopleTotals, overview: Boolean, open: (ShareKind) -> Unit) {
    @Composable fun caption(kind: ShareKind) = remember(totals, overview, kind) {
        val treats = totals.events.filter { it.kind == kind }
        val people = treats.distinctBy { it.person }.size
        val count = treats.distinctBy { it.receipt }.size
        (if (!overview) "" else if (people == 1) "1 person · " else "$people people · ") +
            if (count == 1) "1 expense" else "$count expenses"
    }
    val scale = LocalDensity.current.fontScale
    @Composable fun Stat(kind: ShareKind, title: String, note: String, modifier: Modifier) {
        val amount = money(totals[kind])
        Column(modifier.clickable { open(kind) }.padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f, false), style = MaterialTheme.typography.titleSmall)
                Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
            }
            val main = kind == ShareKind.Treat || kind == ShareKind.TreatReceived
            val type = MaterialTheme.typography
            Text(amount, style = when {
                amount.length * scale > 16 -> type.titleMedium
                main -> type.headlineMedium
                else -> type.titleLarge
            }, color = if (main) LocalGastaColors.current.amount else MaterialTheme.colorScheme.onSurface)
            Text(note, style = type.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Stat(ShareKind.Treat, if (overview) "Spent on treats" else "Treats", caption(ShareKind.Treat), Modifier.weight(1f))
        if (money(totals[ShareKind.Treat]).length * scale <= 10 && scale < 1.3f)
            Illustration(R.drawable.art_treat, size = 100.dp)
    }
    Rule()
    Stat(ShareKind.TreatReceived, ShareKind.TreatReceived.title,
        caption(ShareKind.TreatReceived), Modifier.fillMaxWidth())
    Rule()
    val owed = money(totals.outstanding) + " still owed"
    val stack = maxOf(money(totals[ShareKind.Lent]).length, money(totals[ShareKind.Contribution]).length,
        money(totals.outstanding).length) * scale > 10 || scale > 1.2f
    if (stack) {
        Stat(ShareKind.Lent, "Lent", owed, Modifier.fillMaxWidth())
        Rule()
        Stat(ShareKind.Contribution, "Contributions", "Paid by others", Modifier.fillMaxWidth())
    } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stat(ShareKind.Lent, "Lent", owed, Modifier.weight(1f))
        VerticalDivider(Modifier.height(64.dp), color = LocalGastaColors.current.hairline)
        Stat(ShareKind.Contribution, "Contributions", "Paid by others", Modifier.weight(1f))
    }
    Rule()
}
