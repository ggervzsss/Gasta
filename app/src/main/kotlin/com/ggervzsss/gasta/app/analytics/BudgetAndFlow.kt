package com.ggervzsss.gasta.app.analytics

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

@Composable
internal fun Summary.Budget() {
    val b = report.budget
    ReportHero("Paid from daily budget", display(b.used),
        (if (b.available > 0) percentage(b.used, b.available) + " of " else "") + display(b.available) + " available") {
        show("Paid from budget", ReportLine.Used)
    }
    AmountProgress(b.used, b.available)
    Box(Modifier.padding(vertical = 10.dp)) {
        Line("Used · " + money(b.used), "Left · " + money(b.unused))
    }
    PairOfStats("Average base budget", b.averageBase?.let { display(it) } ?: "—", "Budget days", b.days.toString(),
        { show("Base budget", ReportLine.Base) }, { show("Budget days", ReportLine.Base) })
    Heading("Budget breakdown")
    ReportItem("Base budget", b.base, ReportLine.Base)
    ReportItem("Carry-overs", b.carry, ReportLine.Carry, true)
    ReportItem("Adjustments", b.adjustment, ReportLine.Adjustment, true)
    ReportItem("Transfers", b.moved, ReportLine.Moved, true)
    if (b.returned != 0L) ReportItem("Budget credits", b.returned, ReportLine.Returned, true)
    ReportItem("Other cash movements", b.other, ReportLine.OtherCash, true)
    ReportItem("Paid from budget", -b.used, ReportLine.Used)
    Box(Modifier.padding(vertical = 12.dp)) { Line("Unused across days", display(b.unused)) }
    Text("Unused cash includes amounts set aside. Money carried to another day can appear again in that day’s total.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Heading("Daily budgets", "View all") { show("Daily budgets", ReportLine.Base) }
    report.daily.keys.reversed().filter { report.daily.getValue(it).budgetSet }.take(3).forEach { date ->
        Choice(date.format(fullDate)) {
            show(date.format(fullDate), ReportLine.Source, Period(date.toString(), date.toString(), CASH))
        }
    }
}

@Composable
internal fun Summary.CashFlow(position: Position) {
    val r = report
    ReportHero("Net cash flow", display(r.cashFlow, true), "Internal transfers excluded") {
        show("All movements", ReportLine.Movements)
    }
    Trend(true)
    PairOfStats("Money in", display(r.inflow), "Money out", display(-r.outflow),
        { show("Money in", ReportLine.In) }, { show("Money out", ReportLine.Out) })
    Heading("Sources", "All movements") { show("All movements", ReportLine.Movements) }
    r.sources.forEach { (id, source) ->
        val name = if (id == CASH) "Daily budget" else position.label(id)
        ActionRow(if (id == CASH) R.drawable.art_wallet else R.drawable.art_transfer, name,
            if (source.movements == 1) "1 movement" else "${source.movements} movements",
            display(source.movement, true)) { show(name, ReportLine.Source, period.copy(account = id)) }
        Rule()
    }
    Text("Each source includes transfers and excludes its opening balance.", Modifier.padding(vertical = 8.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Heading("Other movements")
    ReportItem("Internal transfers", r.transfer, ReportLine.Transfers)
    ReportItem("Income", r.income, ReportLine.Income)
    Heading("Loans and repayments", "How it works") { panel(ReportPanel.Loans) }
    ReportItem("Principal paid", r.principalPaid, ReportLine.PrincipalPaid)
    ReportItem("Principal received", r.principalReceived, ReportLine.PrincipalReceived)
    ReportItem("Interest paid", r.categories[SpendingCategory.Interest] ?: 0, ReportLine.InterestPaid)
    r.categories[SpendingCategory.Fees]?.let { ReportItem("Financing fees", it, ReportLine.FinancingFees) }
    ReportItem("Interest received", r.interestReceived, ReportLine.InterestReceived)
    ReportItem("Gifts", r.categories[SpendingCategory.Gifts] ?: 0, ReportLine.Gifts)
    ReportItem("Write-offs", r.loss, ReportLine.Losses)
    Heading("Current balances · today")
    Line("Total holdings", display(position.holdings))
    Line("I owe", display(position.totalOwed(Direction.IOwe)))
    Line("Owed to me", display(position.totalOwed(Direction.OwedToMe)))
}

@Composable
internal fun ExplainReport(loan: Boolean, close: () -> Unit) {
    Panel(if (loan) "Loan amounts" else "About Analytics", close, details = true) {
        if (!loan) {
            Text("My spending shows your net share. Categories and daily highs and lows use purchase amounts.")
            Text("Daily budget includes advances paid for others. Account payments are separate. Days start at 4 AM in Manila.")
            Text("Cash flow counts actual money in and out once. Transfers between balances and opening balances are excluded.")
        }
        Text("Principal reduces what you owe or what someone owes you. It includes linked and record-only repayments.")
        Text("Financed purchases count as you pay. Interest and fees paid are spending. Interest received is income. Recording an existing payment won’t move money twice.")
        Text("Forgiven loans count as gifts when you choose that option. Write-offs are losses and stay out of spending.")
        Primary("Got it", click = close)
    }
}
