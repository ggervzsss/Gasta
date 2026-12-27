package com.ggervzsss.gasta.app.widget

import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import java.time.YearMonth

internal class WidgetData(val home: Dashboard, private val store: LedgerStore) {
    val today: LocalDate = LocalDate.parse(home.today)
    val position = home.position
    private val reports = mutableMapOf<Period, Report>()
    private val treats = mutableMapOf<Period, List<PeopleEvent>>()

    suspend fun report(period: Period) = reports.getOrPut(period) { store.report(period) }
    suspend fun treats(period: Period) = treats.getOrPut(period) {
        store.people(period).filter { it.kind == ShareKind.Treat }
    }

    suspend fun budget() = if (home.active) report(Period(home.today, home.today)).budget else BudgetTotals()

    suspend fun recent(filter: String, source: String?, count: Int): List<Posted> = buildList {
        val period = Period("0001-01-01", home.today, source)
        var offset = 0
        while (size < count) {
            val page = store.read(period, 64, offset)
            for (row in page) {
                val action = row.entry.action
                val include = when (filter) {
                    "Expenses" -> action is Purchase && action.billCycle == null
                    "Payments" -> action is Purchase && action.billCycle != null || action is Repay
                    "Loans" -> action is Loan || action is Repay || action is CloseDebt
                    "Bank & wallet" -> row.effect.changes.keys.any { it != CASH }
                    "Budget changes" -> action is Claim || action is Start || action is Hold ||
                        action is Release || action is Refill || action is Move && CASH in row.effect.changes ||
                        action is External && CASH in row.effect.changes
                    else -> action.inDailyLog() || row.effect.changes.isNotEmpty()
                }
                if (include && !row.effect.opening) add(row)
                if (size == count) break
            }
            if (page.size < 64) break
            offset += page.size
        }
    }
}

internal fun Position.upcoming(today: LocalDate, options: WidgetOptions): List<PaymentItem> {
    val end = when (options.horizon) {
        "Due today" -> today
        "Overdue" -> today.minusDays(1)
        "This month" -> YearMonth.from(today).atEndOfMonth()
        else -> today.plusDays(6)
    }
    val month = YearMonth.from(today)
    val calendar = paymentMonth(emptyList(), month)
    return buildList {
        addAll(calendar.earlier)
        addAll(calendar.open)
        if (YearMonth.from(end) > month) addAll(paymentMonth(emptyList(), month.plusMonths(1)).open)
        // Only outstanding dates are needed here. Avoid loading every repayment receipt.
        if (options.includeLoans) for ((id, debt) in debts) {
            if (debt.direction != Direction.IOwe || debt.due <= 0) continue
            for (part in debt.plan?.dates(debt.due).orEmpty()) {
                if (part.remaining > 0) add(PaymentItem(id, debt.person, PaymentKind.Loan, part.date, part.remaining))
            }
        }
    }.filter { it.date <= end && (options.horizon != "Due today" || it.date == today) }.sortedBy { it.date }
}

internal fun Position.widgetPresets(options: WidgetOptions): List<Pair<String, Preset>> {
    val active = catalog.presets.filterNot { catalog.isArchived(it.category) }.associateBy { it.id }
    val order = if (options.followPins) catalog.pins.filterNotNull() else options.presets
    return order.distinct().mapNotNull { id -> active[id]?.let { "preset-$id" to it } }
}
