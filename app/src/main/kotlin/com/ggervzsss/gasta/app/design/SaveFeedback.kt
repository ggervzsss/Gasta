package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withTimeoutOrNull

internal class SaveNotice(val text: String, val undo: (() -> Unit)? = null)

internal fun Command.savedMessage(): String = when {
    remove.isNotEmpty() -> if (reason == "Cancel budget") "Budget cancelled" else "Transaction removed"
    replace.isNotEmpty() -> "Changes saved"
    add.any { it.action is Start } -> "Budget started"
    else -> when (val action = add.firstOrNull()?.action) {
        is OpenAccount -> "Account added"
        is UpdateAccount -> "Account updated"
        is Claim -> "Carry-over updated"
        is Purchase -> if (action.billCycle == null) "Expense saved" else "Payment recorded"
        is External -> when (action.kind) {
            FlowKind.Increase, FlowKind.Decrease -> "Budget updated"
            FlowKind.OutsideTransfer -> "Transfer recorded"
            FlowKind.Deposit -> "Deposit recorded"
            FlowKind.Withdrawal -> "Withdrawal recorded"
            FlowKind.Interest -> "Interest recorded"
        }
        is Move -> "Transfer recorded"
        is Hold, is Refill -> "Money set aside"
        is Release -> "Money released"
        is Repay, is Settlement -> "Payment recorded"
        is Loan -> "Loan recorded"
        is GroupBuy -> "Group expense saved"
        else -> "Changes saved"
    }
}

// The top sheet is a separate Android window. A notice underneath it would be unreadable
// and Undo would be untappable when returning to a transaction log or a nested form.
internal class FeedbackHost {
    val state = SnackbarHostState()
    val windows = mutableStateListOf<Any>()
}

internal val LocalFeedbackHost = staticCompositionLocalOf<FeedbackHost?> { null }

@Composable
internal fun FeedbackHost.Collect(model: GastaModel) {
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(model, accessibility) {
        model.notices.collectLatest { notice ->
            val base = if (notice.undo == null) 2_000L else 4_000L
            val duration = accessibility?.calculateRecommendedTimeoutMillis(
                base, containsIcons = true, containsText = true, containsControls = notice.undo != null,
            ) ?: base
            state.currentSnackbarData?.dismiss()
            val result = withTimeoutOrNull(duration) {
                state.showSnackbar(notice.text, notice.undo?.let { "Undo" }, duration = SnackbarDuration.Indefinite)
            }
            if (result == SnackbarResult.ActionPerformed) notice.undo?.invoke()
        }
    }
}

@Composable
internal fun FeedbackWindow(modifier: Modifier = Modifier, sheet: Boolean = false) {
    val host = LocalFeedbackHost.current ?: return
    val token = remember { Any() }
    if (sheet) DisposableEffect(host) {
        // A new form must never inherit the previous screen’s success message.
        host.state.currentSnackbarData?.dismiss()
        host.windows.add(token)
        onDispose { host.windows.remove(token) }
    }
    if (if (sheet) host.windows.lastOrNull() === token else host.windows.isEmpty()) {
        SnackbarHost(host.state, modifier) { data ->
            Snackbar(
                modifier = Modifier.padding(horizontal = 12.dp),
                shape = MaterialTheme.shapes.large,
                action = data.visuals.actionLabel?.let { label ->
                    { TextButton(data::performAction) { Text(label, color = MaterialTheme.colorScheme.inversePrimary) } }
                },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (data.visuals.duration == SnackbarDuration.Indefinite) {
                        Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp))
                    }
                    Text(data.visuals.message)
                }
            }
        }
    }
}
