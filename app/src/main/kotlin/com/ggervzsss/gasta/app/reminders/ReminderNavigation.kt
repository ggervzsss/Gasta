package com.ggervzsss.gasta.app.reminders

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.navigation3.runtime.NavKey
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.ledger.Dashboard
import kotlinx.coroutines.launch

@Composable
internal fun ReminderNavigation(
    model: GastaModel, home: Dashboard, notification: AlertRoute?, snacks: SnackbarHostState,
    ready: Boolean, blocked: Boolean, open: (NavKey) -> Unit, details: (String) -> Unit,
    adjust: (Boolean) -> Unit, behindSheet: (NavKey) -> Unit = open,
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(notification, ready, blocked, home.cursor.generation) {
        val target = notification ?: return@LaunchedEffect
        if (!ready) return@LaunchedEffect
        if (blocked) {
            val result = snacks.showSnackbar(if (target.widget) "Shortcut waiting. Return Home." else "Reminder waiting. Return Home.", "Dismiss", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) model.consumeRoute(target)
            return@LaunchedEffect
        }
        val route = target.resolve(home.position, home.cursor.generation)
        if (!model.consumeRoute(target)) return@LaunchedEffect
        when (route) {
            AlertResult.Missing -> scope.launch { snacks.showSnackbar("This item was removed or rescheduled.") }
            is AlertResult.Bill -> behindSheet(BillReminder(route.cycle))
            is AlertResult.Loan -> {
                open(LoanReminder(route.id))
                if (route.paid) scope.launch { snacks.showSnackbar("This installment was already settled.") }
            }
            is AlertResult.Paid -> {
                behindSheet(Bills)
                details(route.receipt)
            }
            AlertResult.Overview -> when (target.page) {
                "Bills" -> open(Bills)
                "Loans" -> open(Loans)
                "Reports" -> open(if (target.id == "insight" && !target.widget) InsightReminder else Reports)
                "Accounts" -> open(Accounts)
                "History" -> open(History)
                "Notes" -> open(Sheets)
                "Groups" -> open(Groups)
                "Reserve" -> open(SetAside)
                "Presets" -> open(Presets())
                "Add", "Decrease" -> adjust(target.page == "Add")
                "Transfer" -> open(Funds(target.id?.takeIf { home.position.accounts[it]?.archived == false }
                    ?: com.ggervzsss.gasta.ledger.CASH, null))
                "Statement", "Deposit", "Withdraw" -> {
                    val id = target.id
                    if (id == null || home.position.accounts[id]?.archived != false) open(Accounts)
                    else if (target.page == "Statement") open(Statement(id, target.page))
                    else behindSheet(Statement(id, target.page))
                }
                "Receipt" -> target.id?.let { details(it) }
                else -> Unit
            }
        }
    }
}
