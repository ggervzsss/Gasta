package com.ggervzsss.gasta.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.loans.*
import com.ggervzsss.gasta.app.payments.*
import com.ggervzsss.gasta.app.payments.Filter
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
    val loans = rememberLoans(model.store, home)
    val bills = home.position.bills
    val data = remember(month, filter, bills, loans) {
        loans?.let { home.position.paymentMonth(it.values, month, filter.types.toSet()) }
    }
    if (data == null || loans == null) {
        Page("Payments", back) { LoadingStatus("Reading payments") }
        return
    }
    fun inspect(item: PaymentItem) {
        target = item.key
        sheet = PaymentSheet.Detail
    }
    val selected = (data.items + data.earlier).find { it.key == target }
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = GastaSize.gutter)) {
        Top("Payments", back) {
            IconButton({ sheet = PaymentSheet.Options }) { Icon(painterResource(R.drawable.ic_more), "Payment options") }
            IconButton({ sheet = PaymentSheet.New }) { Icon(painterResource(R.drawable.ic_plus), "New bill") }
        }
        LazyColumn(state = if (paid) paidList else openList, contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                MonthBar(month, current, ::choose)
                MonthSummary(data) { sheet = PaymentSheet.Summary }
                UnderlinedTabs(listOf("To pay  ${data.open.size}", "Paid  ${data.paid.size}"), if (paid) 1 else 0) { paid = it == 1 }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (month == current && data.earlier.isNotEmpty() && !paid) {
                        TextButton({ sheet = PaymentSheet.Earlier }) { Text("Earlier unpaid · ${data.earlier.size}") }
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton({ sheet = PaymentSheet.Filter }) { Text(if (filter == Filter.All) "Filter" else filter.title) }
                }
                if (if (paid) data.paid.isEmpty() else data.open.isEmpty()) {
                    StatusMessage(R.drawable.art_menu_payments,
                        if (paid) "No completed payments" else if (data.paid.isEmpty()) "Nothing scheduled" else "All paid",
                        if (paid) "Payments appear in the month they were due." else "Bills and loan installments due this month appear here.") {
                        if (!paid) Primary(if (bills.isEmpty()) "Add your first bill" else "Add bill") { sheet = PaymentSheet.New }
                    }
                }
            }
            if (paid) scheduleRows("Completed", data.paid, today, loans, ::inspect)
            else {
                scheduleRows("Overdue", data.open.filter { it.date < today }, today, loans, ::inspect)
                scheduleRows("Today", data.open.filter { it.date == today }, today, loans, ::inspect)
                scheduleRows(if (month == current) "Coming up" else "Scheduled",
                    data.open.filter { it.date > today }, today, loans, ::inspect)
            }
        }
    }
    when (sheet) {
        PaymentSheet.Filter -> Panel("Show payments", close) {
            Filter.entries.forEach {
                Choice(it.title, selected = filter == it) { filter = it; openList.requestScrollToItem(0); paidList.requestScrollToItem(0); close() }
            }
        }
        PaymentSheet.Summary -> Panel(month.format(monthLabel), close) {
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
        PaymentSheet.Options -> Panel("Payment options", close) {
            Choice("Archived bills") { sheet = PaymentSheet.Archived }
            Choice("Monthly breakdown") { sheet = PaymentSheet.Summary }
            Text("Schedules come from Loans. A repayment recorded from either place updates both.")
        }
        PaymentSheet.Archived -> Panel("Archived bills", close) {
            val archived = bills.values.filter { it.archived }
            if (archived.isEmpty()) Text("No archived bills.")
            archived.forEach { bill ->
                Choice(bill.name, "Restore bill · " + bill.due) {
                    model.submit(home.command(add = listOf(model.entry(bill.edit().copy(archived = false)))), close)
                }
            }
        }
        PaymentSheet.Earlier -> Panel("Earlier unpaid", close) {
            data.earlier.forEach { item -> Choice(item.name, item.date.format(fullDate)) { inspect(item) } }
        }
        PaymentSheet.Edit, PaymentSheet.New -> {
            val editing = if (sheet == PaymentSheet.Edit) bills[selected?.id] else null
            BillEditor(editing, if (month == current) today else month.atDay(1), home, model, busy, close) {
                filter = Filter.All
                choose(YearMonth.from(it))
            }
        }
        PaymentSheet.Detail -> if (selected == null) Panel("Schedule changed", close) {
            Text("This item has moved or been removed. Review the updated month.")
            Primary("View month", click = close)
        } else PaymentDetails(selected, loans[selected.id], home, model, busy, close,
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
