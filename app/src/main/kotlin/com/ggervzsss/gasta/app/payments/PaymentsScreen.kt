package com.ggervzsss.gasta.app.payments

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.guide.*
import com.ggervzsss.gasta.app.loans.*
import com.ggervzsss.gasta.ledger.*
import java.time.YearMonth

private enum class PaymentSheet { Filter, Summary, New, Detail, Options, Archived, Earlier, Edit }

@Composable
fun BillsScreen(home: Dashboard, model: GastaModel, busy: Boolean, back: () -> Unit, details: (String) -> Unit, initialCycle: String? = null) {
    val today = bankDate(model.clock.millis())
    val current = YearMonth.from(today)
    var key by rememberSaveable { mutableStateOf(initialCycle?.takeLast(10)?.take(7) ?: current.toString()) }
    var target by rememberSaveable { mutableStateOf(initialCycle) }
    var filter by rememberSaveable { mutableStateOf(Filter.All) }
    var sheet by rememberSaveable { mutableStateOf(if (initialCycle == null) null else PaymentSheet.Detail) }
    var viaOptions by rememberSaveable { mutableStateOf(false) }
    var paid by rememberSaveable { mutableStateOf(false) }
    val month = YearMonth.parse(key)
    val openList = rememberLazyListState()
    val paidList = rememberLazyListState()
    val close = { sheet = null }
    fun choose(value: YearMonth) {
        key = value.toString()
        paid = false
        openList.requestScrollToItem(0)
        paidList.requestScrollToItem(0)
        close()
    }
    val snapshot = rememberLoans(model.store, home, back)
    if (snapshot == null) {
        Page("Payments", back) { LoadingStatus("Reading payments") }
        return
    }
    val blocked = busy || !snapshot.current(home)
    val shown = snapshot.home
    val loans = snapshot.history
    val bills = shown.position.bills
    val data = remember(month, filter, bills, loans) {
        shown.position.paymentMonth(loans.values, month, filter.types.toSet())
    }
    fun inspect(item: PaymentItem) {
        target = item.key
        sheet = PaymentSheet.Detail
    }
    val sections = remember(data, today, paid, month, current) {
        if (paid) mapOf("Completed" to data.paid).filterValues { it.isNotEmpty() }
        else data.open.groupBy {
            when {
                it.date < today -> "Overdue"
                it.date == today -> "Today"
                month == current -> "Coming up"
                else -> "Scheduled"
            }
        }
    }
    val selected = (data.items + data.earlier).find { it.key == target }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = GastaSize.gutter)) {
        Top("Payments", back) {
            IconButton({ viaOptions = true; sheet = PaymentSheet.Options }) { Icon(painterResource(R.drawable.ic_more), "Payment options") }
            IconButton({ sheet = PaymentSheet.New }, Modifier.guide(Tour.Dues)) { Icon(painterResource(R.drawable.ic_plus), "New bill") }
        }
        LazyColumn(state = if (paid) paidList else openList, contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                MonthBar(month, current, ::choose)
                MonthSummary(data) { viaOptions = false; sheet = PaymentSheet.Summary }
                UnderlinedTabs(listOf("To pay  ${data.open.size}", "Paid  ${data.paid.size}"), if (paid) 1 else 0) { paid = it == 1 }
                if (month == current && data.earlier.isNotEmpty() && !paid) {
                    TextButton({ sheet = PaymentSheet.Earlier }) { Text("Earlier unpaid · ${data.earlier.size}") }
                }
                if (sections.isEmpty()) {
                    PaymentHeading("", filter) { sheet = PaymentSheet.Filter }
                    StatusMessage(R.drawable.art_menu_payments,
                        if (paid) "No completed payments" else if (data.paid.isEmpty()) "Nothing scheduled" else "All paid",
                        if (paid) "Payments appear in the month they were due." else "Bills and loan installments due this month appear here.") {
                        if (!paid) Primary(if (bills.isEmpty()) "Add your first bill" else "Add bill") { sheet = PaymentSheet.New }
                    }
                }
            }
            sections.entries.forEachIndexed { index, (label, rows) ->
                item { PaymentHeading(label, filter.takeIf { index == 0 }) { sheet = PaymentSheet.Filter } }
                scheduleRows(rows, today, loans, shown.position, ::inspect)
            }
        }
    }
    when (sheet) {
        PaymentSheet.Filter -> Panel("Show payments", close) {
            val finish = sheetFinish()
            Filter.entries.forEach {
                Choice(it.title, selected = filter == it) {
                    finish {
                        filter = it
                        openList.requestScrollToItem(0)
                        paidList.requestScrollToItem(0)
                        close()
                    }
                }
            }
        }
        PaymentSheet.Options, PaymentSheet.Archived, PaymentSheet.Summary -> {
            val page = sheet
            val heading = when (page) {
                PaymentSheet.Options -> "Payment options"
                PaymentSheet.Archived -> "Archived bills"
                else -> month.format(monthLabel)
            }
            val previous: (() -> Unit)? = if (page == PaymentSheet.Archived || page == PaymentSheet.Summary && viaOptions)
                ({ sheet = PaymentSheet.Options }) else null
            Panel(heading, close, details = page == PaymentSheet.Summary, scrollKey = page, stepBack = previous) {
                when (page) {
                    PaymentSheet.Options -> {
                        Choice("Archived bills") { sheet = PaymentSheet.Archived }
                        Choice("Monthly breakdown") { sheet = PaymentSheet.Summary }
                        Text("Schedules come from Loans. A repayment recorded from either place updates both.")
                    }
                    PaymentSheet.Archived -> {
                        val archived = bills.values.filter { it.archived }
                        if (archived.isEmpty()) Text("No archived bills.")
                        archived.forEach { bill ->
                            Choice(bill.name, "Restore bill · " + bill.due) {
                                if (!blocked) model.submit(shown.command(
                                    add = listOf(model.entry(bill.edit().copy(archived = false))),
                                ), close)
                            }
                        }
                    }
                    else -> {
                        MoneyTotal("Left to pay", data.remaining)
                        Line("Recurring bills", money(data.leftFor(PaymentKind.Monthly)))
                        Line("One-time bills", money(data.leftFor(PaymentKind.Once)))
                        Line("Loan payments", money(data.leftFor(PaymentKind.Loan)))
                        Line("Already paid", money(data.applied))
                        Line("Known total", money(data.knownTotal))
                        data.open.filter { it.remaining == null }.forEach { Choice(it.name, "Set amount") { inspect(it) } }
                        Text("Early and late payments stay in their due month. Unknown amounts are excluded from totals.")
                        Primary("Done", click = close)
                    }
                }
            }
        }
        PaymentSheet.Earlier -> Panel("Earlier unpaid", close) {
            data.earlier.forEach { item -> Choice(item.name, item.date.format(fullDate)) { inspect(item) } }
        }
        PaymentSheet.Edit, PaymentSheet.New -> {
            val editing = if (sheet == PaymentSheet.Edit) bills[selected?.id] else null
            BillEditor(editing, if (month == current) today else month.atDay(1), shown, model, blocked, close) {
                filter = Filter.All
                choose(YearMonth.from(it))
            }
        }
        PaymentSheet.Detail -> if (selected == null) Panel("Schedule changed", close) {
            Text("This item has moved or been removed. Review the updated month.")
            Primary("View month", click = close)
        } else PaymentDetails(selected, loans[selected.id], shown, model, blocked, close,
            edit = { sheet = PaymentSheet.Edit },
            goTo = { choose(YearMonth.from(it)) },
            receipt = { close(); details(it) },
            saved = { id, complete ->
                choose(YearMonth.from(selected.date))
                paid = complete
                details(id)
            })
        null -> Unit
    }
}
