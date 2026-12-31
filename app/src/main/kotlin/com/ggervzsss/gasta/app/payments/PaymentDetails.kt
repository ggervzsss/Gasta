package com.ggervzsss.gasta.app.payments

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.loans.*
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate

private enum class DetailPage { Overview, Schedule, Amount, Payment, Edit, Archive }

@Composable
internal fun PaymentDetails(
    item: PaymentItem, loan: LoanHistory?, home: Dashboard, model: GastaModel, busy: Boolean,
    close: () -> Unit, edited: (LocalDate) -> Unit, goTo: (LocalDate) -> Unit,
    receipt: (String) -> Unit, saved: (String, Boolean) -> Unit,
) {
    val bill = home.position.bills[item.id]
    var page by rememberSaveable(item.key) { mutableStateOf(DetailPage.Overview) }
    val back = { page = DetailPage.Overview }
    val step = when {
        page == DetailPage.Edit && bill != null ->
            billEditorStep(bill, item.date, home, model, busy, back, edited)
        page == DetailPage.Archive && bill != null -> PanelStep("Archive bill?", back) {
            Text(bill.name)
            Text("Hide this bill from upcoming payments. Recorded payments stay in History.")
            Primary("Archive bill", !busy) {
                model.submit(home.command(add = listOf(model.entry(bill.edit().copy(archived = true)))), close)
            }
            TextButton(back) { Text("Cancel") }
        }
        item.paid && page == DetailPage.Payment ->
            PanelStep("Already paid") {
                Text("The payment was recorded elsewhere. Your schedule is up to date.")
                item.receipts.forEach { id -> Choice("View receipt") { receipt(id) } }
            }
        page == DetailPage.Payment && loan != null ->
            repaymentStep(listOf(loan), home, model, busy, requireNotNull(item.remaining),
                back, installment = true, posted = saved, receipt = receipt)
        page == DetailPage.Payment && bill?.amountDue != null && bill.cycle == item.key ->
            billPaymentStep(bill, home, model, busy, back) { saved(it, true) }
        page == DetailPage.Payment -> PanelStep("Bill changed", back) { Primary("Review bill", click = back) }
        page == DetailPage.Amount && bill != null -> billAmountStep(bill, home, model, busy, back, back)
        page == DetailPage.Schedule && loan != null ->
            PanelStep(item.name, back, scrollKey = DetailPage.Schedule) {
                Line("Original loan", money(loan.debt.principal))
                Line("Outstanding", money(loan.debt.due))
                Text("Repayment schedule", style = MaterialTheme.typography.titleMedium)
                loan.schedule.forEach { part ->
                    Line(part.due.date.format(fullDate), if (part.paid) "Paid" else money(part.due.remaining))
                    part.allocations.forEach {
                        Choice("Receipt · " + it.date.format(fullDate), money(it.amount)) { receipt(it.receipt) }
                    }
                }
                Text("Each payment updates the same loan balance in Loans and Payments.")
                Primary("Back to payment", click = back)
            }
        else -> PanelStep(if (bill == null) "Loan payment" else "Bill details", details = true,
            action = if (bill == null || item.paid || item.earlierDue != null) null else ({
                SheetOptions("Bill options", !busy,
                    SheetOption("Edit bill") { page = DetailPage.Edit },
                    SheetOption("Archive bill") { page = DetailPage.Archive })
            })) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Illustration(item.art(home.position, loan), size = 58.dp)
                Text(item.name, style = MaterialTheme.typography.titleMedium)
                val amount = if (item.paid) item.applied else item.remaining
                Text(amount?.let(::money) ?: "Amount pending", style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold, color = LocalGastaColors.current.amount)
                Text(item.label())
            }
            Line("Due date", item.date.format(fullDate))
            if (bill != null) {
                Line("Category", home.position.catalog.category(bill.category)?.name ?: "General")
                if (bill.note.isNotBlank()) Text(bill.note)
                if (bill.monthly && !bill.archived && !item.paid) {
                    bill.dueIn(java.time.YearMonth.from(item.date).plusMonths(1))?.let { Line("Next due date", it.format(fullDate)) }
                }
            }
            if (loan != null) {
                Line("For", loan.loanLabel())
                Line("Loan balance", money(loan.debt.due))
                Choice("Repayment schedule") { page = DetailPage.Schedule }
            }
            val earlier = item.earlierDue
            if (item.paid) Text("Already paid", style = MaterialTheme.typography.titleMedium)
            if (item.applied > 0 && !item.paid) Line("Already paid", money(item.applied))
            for (id in item.receipts) {
                val part = item.installment?.allocations?.find { it.receipt == id }
                val paidOn = part?.date ?: item.paidOn
                val timing = when {
                    paidOn == null -> ""
                    paidOn < item.date -> "Early · "
                    paidOn > item.date -> "Late · "
                    else -> ""
                }
                Choice("View receipt", timing + paidOn?.format(fullDate).orEmpty() + " · " + money(part?.amount ?: item.applied)) {
                    receipt(id)
                }
            }
            if (!item.paid) {
                when {
                    earlier != null -> {
                        Text("Record the earlier payment due ${earlier.format(fullDate)} first.")
                        Primary("View earlier month") { goTo(earlier) }
                    }
                    item.remaining == null -> Primary("Set bill amount") { page = DetailPage.Amount }
                    else -> Primary("Record payment", !busy) { page = DetailPage.Payment }
                }
            }
        }
    }
    step.Show(close)
}
