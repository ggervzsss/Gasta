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
) {
    val scope = rememberCoroutineScope()
    LaunchedEffect(notification, ready, blocked, home.cursor.generation) {
        val target = notification ?: return@LaunchedEffect
        if (!ready) return@LaunchedEffect
        if (blocked) {
            val result = snacks.showSnackbar("Reminder waiting. Return Home when you’re ready.", "Dismiss", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) model.notificationTarget.compareAndSet(target, null)
            return@LaunchedEffect
        }
        val route = target.resolve(home.position, home.cursor.generation)
        model.notificationTarget.compareAndSet(target, null)
        when (route) {
            AlertResult.Missing -> scope.launch { snacks.showSnackbar("This item was removed or rescheduled.") }
            is AlertResult.Bill -> open(BillReminder(route.cycle))
            is AlertResult.Loan -> {
                open(LoanReminder(route.id))
                if (route.paid) scope.launch { snacks.showSnackbar("This installment was already settled.") }
            }
            is AlertResult.Paid -> {
                open(Bills)
                details(route.receipt)
            }
            AlertResult.Overview -> when (target.page) {
                "Bills" -> open(Bills)
                "Loans" -> open(Loans)
                "Reports" -> open(Reports)
                else -> Unit
            }
        }
    }
}
