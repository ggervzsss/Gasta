package com.ggervzsss.gasta.app.design

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ggervzsss.gasta.app.settings.Feedback
import com.ggervzsss.gasta.app.settings.rememberHaptics
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.ledger.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withTimeoutOrNull

internal data class SaveNotice(
    override val message: String,
    val feedback: Feedback? = null,
    val undo: (() -> Unit)? = null,
) : SnackbarVisuals {
    override val actionLabel = undo?.let { "Undo" }
    override val withDismissAction = false
    override val duration = SnackbarDuration.Indefinite // Collect applies the accessibility timeout.
}

internal fun Command.savedMessage(): String = when {
    reason == "Delete money note" -> "Note deleted"
    reason == "Remove note activity" -> "Removed from note"
    add.lastOrNull()?.action is GroupBuy -> "Group expense saved"
    remove.isNotEmpty() -> if (reason == "Cancel budget") "Budget cancelled" else "Transaction removed"
    replace.isNotEmpty() -> "Changes saved"
    add.any { it.action is Start } -> "Budget started"
    else -> when (val action = add.firstOrNull()?.action) {
        is OpenSheet -> "Note saved"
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
        is SetLoanGroup -> when {
            add.size > 1 -> "Loan moved"
            action.group == null -> "Loan group created"
            action.loans.size < 2 -> "Loans ungrouped"
            else -> "Loan group updated"
        }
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
internal fun FeedbackHost.Collect(model: GastaModel, onDismiss: () -> Unit = {}) {
    val dismiss by rememberUpdatedState(onDismiss)
    val accessibility = LocalAccessibilityManager.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val haptics = rememberHaptics()
    LaunchedEffect(model, accessibility, lifecycle, haptics) {
        model.notices.collectLatest { notice ->
            // Both activities collect once, above any sheets. Never replay an alert on resume.
            val kind = notice.feedback
            if (kind != null && model.appearance.value?.allows(kind) == true &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                haptics.saveNotice()
            }
            val base = if (notice.undo == null) 2_000L else 4_000L
            val duration = accessibility?.calculateRecommendedTimeoutMillis(
                base, containsIcons = true, containsText = true, containsControls = notice.undo != null,
            ) ?: base
            state.currentSnackbarData?.dismiss()
            val result = withTimeoutOrNull(duration) {
                state.showSnackbar(notice)
            }
            if (result == SnackbarResult.ActionPerformed) notice.undo?.invoke()
            else dismiss()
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
        SnackbarHost(host.state, modifier) { data -> NoticeBubble(data) }
    }
}

@Composable
private fun NoticeBubble(data: SnackbarData) {
    val palette = LocalGastaColors.current
    val colors = MaterialTheme.colorScheme
    val action = data.visuals.actionLabel
    val saved = data.visuals is SaveNotice
    val radius = 26.dp
    Surface(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).widthIn(max = 440.dp),
        shape = RoundedCornerShape(radius), shadowElevation = 5.dp,
        color = colors.surface, contentColor = colors.onSurface,
    ) {
        Row(
            Modifier.glassPanel(palette.dark, radius, floating = true)
                .heightIn(min = 52.dp).padding(start = 10.dp, end = if (action == null) 20.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                painterResource(if (saved) R.drawable.ic_check else R.drawable.ic_info), null,
                Modifier.size(32.dp).background(colors.primary, CircleShape).padding(6.dp),
                tint = colors.onPrimary,
            )
            Text(data.visuals.message, Modifier.weight(1f, fill = false).padding(vertical = 10.dp),
                style = MaterialTheme.typography.titleSmall)
            if (action != null) {
                if (saved) TextButton(data::performAction, Modifier.heightIn(min = GastaSize.touch)) {
                    Text(action, color = colors.primary)
                }
                else IconButton(data::performAction, Modifier.size(GastaSize.touch)) {
                    Icon(painterResource(R.drawable.ic_close), action, Modifier.size(20.dp), tint = colors.primary)
                }
            }
        }
    }
}
