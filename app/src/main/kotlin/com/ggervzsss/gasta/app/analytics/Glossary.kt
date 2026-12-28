package com.ggervzsss.gasta.app.analytics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun Summary.Glossary(close: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf<String?>("Net cash flow") }
    Panel("Analytics glossary", close) {
        Text(period.range(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column {
            @Composable fun Term(title: String, definition: String, example: @Composable () -> Unit = {}) {
                val active = expanded == title
                val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                Row(Modifier.fillMaxWidth().heightIn(min = GastaSize.touch)
                    .semantics { stateDescription = if (active) "Expanded" else "Collapsed" }
                    .clickable { expanded = if (active) null else title },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = tint)
                    Icon(painterResource(R.drawable.ic_chevron), null,
                        Modifier.size(18.dp).rotate(if (active) -90f else 90f), tint = tint)
                }
                if (active) {
                    Text(definition, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    example()
                    Spacer(Modifier.height(14.dp))
                }
                Rule()
            }
            val net = report.cashFlow
            val explanation = when {
                net < 0 -> "You paid or withdrew ${money(-net)} more than you received."
                net > 0 -> "You received ${money(net)} more than went out."
                report.inflow == 0L -> "No money came in or went out during this period."
                else -> "The same amount came in and went out."
            }
            Term("Net cash flow", "Money in minus money out. $explanation") {
                Surface(Modifier.fillMaxWidth().padding(top = 10.dp), shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Line("Money in", display(report.inflow))
                        Line("Money out", display(-report.outflow))
                        Rule()
                        Line("Net cash flow", display(net, true))
                    }
                }
            }
            Term("My spending", "Your share of purchases, gifts, paid interest and fees, less any past credits. " +
                "Financed purchases count as you pay. Categories and daily highs and lows use amounts before credits.")
            Term("Money in", "Money entering your accounts or daily budget from outside Gasta. " +
                "This can include deposits, borrowed cash and repayments you received.")
            Term("Money out", "Money leaving your accounts or daily budget. It includes purchases, withdrawals and " +
                "loan payments, even when only part counts as spending.")
            Term("Income", "Money recorded as income, such as new daily funds and interest earned. " +
                "Gasta recorded ${display(report.income)} in income this period.")
            Term("Opening balance", "Money you already had when you added an account. It counts toward your balance " +
                "and stays out of money in.")
            Term("Internal transfer", "Moving money between your tracked accounts or daily budget. " +
                "Your total stays the same, so it counts toward neither money in nor money out.")
            Term("Loan principal", "The original amount borrowed or lent. Repaying cash principal reduces your debt " +
                "without adding to spending. Record-only repayments can reduce a debt without moving cash.")
            Term("Interest and fees", "The extra cost of borrowing. If you pay ₱1,000 toward a cash loan with ₱100 " +
                "in interest and ₱900 in principal, money out is ₱1,000 and spending is ₱100.")
            Term("Daily budget", "Money available for a budget day starting at 4 AM in Manila. Budget use includes " +
                "advances paid for others. Purchases paid directly from accounts are separate.")
            Term("Carry-over", "Unspent budget money brought forward to another day. It can be available again " +
                "without increasing money in.")
            Term("Treats", "What you spent on others without expecting repayment. It is already included in My spending.")
            Term("Treats for me", "What someone else paid for you without expecting repayment. " +
                "It does not change your spending, income or debt.")
            Term("Lent", "What you covered on shared expenses expecting repayment. Still owed shows how much " +
                "remained on those shares at the end of this period, after payments and offsets.")
            Term("Contributions", "What other people paid directly toward shared expenses. Their part does not " +
                "increase your spending, income or debt.")
            Term("Gifts and write-offs", "Forgiving a debt as a gift increases spending. A write-off is a separate " +
                "loss. Neither moves money again.")
        }
    }
}
