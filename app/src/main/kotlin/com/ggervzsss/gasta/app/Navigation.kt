package com.ggervzsss.gasta.app

import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.ggervzsss.gasta.app.accounts.AccountsScreen
import com.ggervzsss.gasta.app.accounts.StatementScreen
import com.ggervzsss.gasta.app.accounts.LocalAccountTransition
import com.ggervzsss.gasta.app.analytics.ReportScreen
import com.ggervzsss.gasta.app.budget.*
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.entry.DraftModel
import com.ggervzsss.gasta.app.entry.EntryOverlay
import com.ggervzsss.gasta.app.groups.GroupsScreen
import com.ggervzsss.gasta.app.history.HistoryFilter
import com.ggervzsss.gasta.app.history.HistoryScreen
import com.ggervzsss.gasta.app.history.historyFilterSaver
import com.ggervzsss.gasta.app.home.DayReview
import com.ggervzsss.gasta.app.home.HomeScreen
import com.ggervzsss.gasta.app.home.TransactionLog
import com.ggervzsss.gasta.app.loans.LoansScreen
import com.ggervzsss.gasta.app.notes.SheetsScreen
import com.ggervzsss.gasta.app.payments.BillsScreen
import com.ggervzsss.gasta.app.presets.PresetsScreen
import com.ggervzsss.gasta.app.presets.QuickExpense
import com.ggervzsss.gasta.app.presets.recordQuickExpense
import com.ggervzsss.gasta.app.receipts.ReceiptPanel
import com.ggervzsss.gasta.app.reminders.ReminderNavigation
import com.ggervzsss.gasta.app.settings.*
import com.ggervzsss.gasta.ledger.*

private enum class Sheet { Budget, Menu, Log, Setup, Add, Decrease, Transfer, Receipt, Cancel }

@Composable
fun GastaNavigation(model: GastaModel, home: Dashboard, style: Appearance, busy: Boolean, flying: Boolean, statementVisible: (Boolean) -> Unit = {}) {
    val stack = rememberNavBackStack(Home)
    var bankHeader by remember { mutableStateOf(false) }
    SideEffect { statementVisible(bankHeader) }
    var transferFrom by rememberSaveable { mutableStateOf<String?>(null) }
    var transferTo by rememberSaveable { mutableStateOf<String?>(null) }
    var reviewed by rememberSaveable(stateSaver = historyFilterSaver) { mutableStateOf(HistoryFilter()) }
    var historyDay by rememberSaveable { mutableStateOf<String?>(null) }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    var showReceiptAmounts by rememberSaveable { mutableStateOf(false) }
    var receipt by rememberSaveable { mutableStateOf("") }
    val drafts: DraftModel = viewModel()
    val draftState by drafts.state.collectAsStateWithLifecycle()
    val draftError by drafts.failed.collectAsStateWithLifecycle()
    val editor = draftState?.generation == home.cursor.generation && draftState?.working != null
    LaunchedEffect(home.cursor.generation) { drafts.load(home.cursor.generation) }
    LaunchedEffect(draftError) { if (draftError) model.draftFailure() }
    var origin by remember { mutableStateOf(Rect.Zero) }
    val feedbackHost = remember { FeedbackHost() }
    feedbackHost.Collect(model)
    val snacks = feedbackHost.state
    val dismiss = { sheet = null }
    // A previous task's message must never intercept the calculator's fixed Save row.
    LaunchedEffect(editor) { if (editor) snacks.currentSnackbarData?.dismiss() }
    val back = {
        snacks.currentSnackbarData?.dismiss()
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
        Unit
    }
    fun open(page: NavKey) {
        snacks.currentSnackbarData?.dismiss()
        if (page is Funds) {
            transferFrom = page.from
            transferTo = page.to
            sheet = Sheet.Transfer
            return
        }
        dismiss()
        if (page == History) { historyDay = null; reviewed = HistoryFilter() }
        stack.add(page)
    }
    fun show(which: Sheet) {
        snacks.currentSnackbarData?.dismiss()
        sheet = which
    }
    val notification by model.notificationTarget.collectAsStateWithLifecycle()
    fun details(id: String) {
        showReceiptAmounts = false
        receipt = id
        show(Sheet.Receipt)
    }
    ReminderNavigation(model, home, notification, snacks,
        ready = draftState != null && !busy, blocked = editor || sheet != null || stack.last() != Home,
        open = ::open, details = ::details)

    fun buy(expense: QuickExpense) {
        val operation = draftState?.quickOperation ?: newId()
        model.recordQuickExpense(home, expense, operation, ::details) {
            if (stack.last() is Presets || stack.last() is SetAside) back()
            val current = drafts.state.value
            if (editor && current?.quickOperation == operation) {
                drafts.update(current.copy(quickOperation = newId()))
            }
        }
    }

    val entryFeedback = interactionFeedback(Feedback.Entry)
    val closeEntry = { entryFeedback(); drafts.close() }
    val needsAmount = when (sheet) {
        null, Sheet.Menu, Sheet.Log -> false
        Sheet.Receipt -> showReceiptAmounts
        else -> true
    }
    CompositionLocalProvider(LocalFeedbackHost provides feedbackHost, LocalBankHeader provides bankHeader) {
        AmountVisibility(
            masked = style.masked,
            requiresAmount = !stack.last().canBrowseMasked() || needsAmount || editor,
            cancel = {
                when {
                    sheet != null -> dismiss()
                    !stack.last().canBrowseMasked() -> back()
                    editor -> drafts.close()
                }
            },
            alwaysShow = { model.preferences(style.copy(masked = false)) },
        ) {
            Box(Modifier.fillMaxSize()) {
                val pages = entryProvider<NavKey> {
                    entry<Home> {
                        Box(if (editor) Modifier.clearAndSetSemantics {} else Modifier) {
                            HomeScreen(
                                home, style.masked,
                                onMask = { model.preferences(style.copy(masked = !style.masked)) },
                                onSettings = { open(Settings) }, budgetForm = { StartBudget(model, home, busy) },
                                onRollover = { show(Sheet.Setup) },
                                onAdd = { show(Sheet.Add) }, onDecrease = { show(Sheet.Decrease) },
                                onTransfer = { open(Funds(CASH, null)) },
                                onHistory = { open(History) }, onLog = { show(Sheet.Log) }, onReceipt = ::details,
                                onBudget = { show(Sheet.Budget) }, onReserves = { open(SetAside) },
                                onEntry = {
                                    entryFeedback()
                                    dismiss()
                                    if (draftState?.generation == home.cursor.generation) drafts.open(home, model.clock.millis())
                                    else model.launchChecked {
                                        drafts.load(home.cursor.generation)
                                        drafts.open(home, model.clock.millis())
                                    }
                                },
                                onAccounts = { open(Accounts) },
                                onMenu = { show(Sheet.Menu) }, menuOpen = sheet == Sheet.Menu,
                                onDismissMenu = dismiss,
                                onDestination = ::open,
                                unobscured = !editor && stack.last() == Home,
                                entryModifier = Modifier.onGloballyPositioned { origin = it.boundsInRoot() },
                            )
                        }
                        EntryLayer(editor, origin) { preview ->
                            EntryOverlay(model, drafts, home, busy, preview,
                                onClose = closeEntry, onManage = { slot, id -> open(Presets(slot, id)) },
                                onBuy = ::buy, onSetup = { show(Sheet.Setup) }, onReserves = { open(SetAside) },
                                navigate = { page -> drafts.close(); open(page) })
                        }
                    }
                    entry<SetAside> {
                        SetAsideScreen(home, model, busy, back, { show(Sheet.Setup) }, ::buy)
                    }
                    entry<Accounts> {
                        AccountsScreen(home, model, back, { open(Statement(it)) }, { open(Funds(it, null)) }, ::details)
                    }
                    entry<Statement> { page ->
                        StatementScreen(page.id, home, model, back, { open(Funds(page.id, null)) }, ::details,
                            headerVisible = { bankHeader = it })
                    }
                    entry<History> {
                        Box(if (editor) Modifier.clearAndSetSemantics {} else Modifier) {
                            HistoryScreen(home, model, style.masked, back, ::details, historyDay, { day ->
                                val at = if (day == home.today) null else java.time.LocalDate.parse(day)
                                    .atTime(12,0).atZone(MANILA).toInstant().toEpochMilli()
                                drafts.open(home, model.clock.millis(), at)
                            }, review = reviewed.takeIf { it.receiptIds.isNotEmpty() })
                        }
                        EntryLayer(editor, Rect.Zero) { preview ->
                            EntryOverlay(model, drafts, home, busy, preview,
                                onClose = { drafts.close() }, onManage = { slot, id -> open(Presets(slot, id)) },
                                onBuy = ::buy, onSetup = { show(Sheet.Setup) }, onReserves = { open(SetAside) },
                                navigate = ::open, history = true)
                        }
                    }
                    entry<Reports> { ReportScreen(home, model, back, ::details) }
                    entry<Recovery> { com.ggervzsss.gasta.app.recovery.RecoveryScreen(viewModel(), home, back) }
                    entry<Loans> { LoansScreen(home, model, busy, back, ::details) }
                    entry<Bills> { BillsScreen(home, model, busy, back, ::details) }
                    entry<BillReminder> { BillsScreen(home, model, busy, back, ::details, it.cycle) }
                    entry<LoanReminder> { LoansScreen(home, model, busy, back, ::details, it.id) }
                    entry<Groups> { GroupsScreen(home, model, busy, back) }
                    entry<Sheets> { SheetsScreen(home, model, busy, back) }
                    entry<Settings> {
                        SettingsScreen(style, model, home.position.catalog, back,
                            categories = { open(Presets(categories = true)) }, presets = { open(Presets()) },
                            recovery = { open(Recovery) }, reminders = { open(Reminders) })
                    }
                    entry<Reminders> { com.ggervzsss.gasta.app.reminders.ReminderScreen(model, back) }
                    entry<Presets> { route ->
                        PresetsScreen(home.position, { catalog, done ->
                            model.submit(home.command(add = listOf(model.entry(ChangeCatalog(catalog)))),done)
                        }, ::buy, back, busy, model, home, route.slot, route.edit, route.categories,
                            history = { filter -> open(History); reviewed = filter }, start = { show(Sheet.Setup) })
                    }
                }
                val forward = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
                SharedTransitionLayout(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalAccountTransition provides this) {
                        NavDisplay(
                            backStack = stack,
                            sharedTransitionScope = this,
                            modifier = Modifier.fillMaxSize(),
                            onBack = back,
                            transitionSpec = { pageSlide(forward, GastaMotion.PageOpen) },
                            popTransitionSpec = { pageSlide(-forward, GastaMotion.PageBack) },
                            // Follow Android's gesture progress directly, including reversal on cancellation.
                            predictivePopTransitionSpec = { pageSlide(-forward, GastaMotion.PageBack, predictive = true) },
                            entryProvider = pages,
                        )
                    }
                }
                val editing = editor && (stack.last() == Home || stack.last() == History)
                FeedbackWindow(if (editing) Modifier.align(Alignment.TopCenter).statusBarsPadding()
                    else Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp))
            }

            DayReview(model, home, !flying && stack.last() == Home && draftState != null && !editor &&
                sheet == null && !style.masked && !busy && notification == null,
                { open(History); historyDay = home.cursor.lastStart })
            when (sheet) {
                null -> Unit
                Sheet.Menu -> Unit // Anchored in Home alongside the gesture target.
                Sheet.Log -> TransactionLog(model, home, style.masked, busy, dismiss) { day ->
                    open(History)
                    historyDay = day
                }
                Sheet.Budget -> BudgetPanel(model, home, busy, dismiss,
                    reserve = { open(SetAside) }, cancel = { show(Sheet.Cancel) },
                    setup = { show(Sheet.Setup) }, activity = { show(Sheet.Log) })
                Sheet.Setup -> SetupPanel(model, home, busy, dismiss)
                Sheet.Add, Sheet.Decrease -> AdjustPanel(model, home, sheet == Sheet.Add, busy, dismiss,
                    transfer = { open(Funds(null, CASH)) })
                Sheet.Transfer -> TransferPanel(home, model, Funds(transferFrom, transferTo), busy, dismiss)
                Sheet.Cancel -> CancelPanel(model, home, busy, dismiss) { open(it) }
                Sheet.Receipt -> ReceiptPanel(model, home, receipt, style.masked && !showReceiptAmounts && stack.last().canBrowseMasked(),
                    busy, dismiss, reveal = { showReceiptAmounts = true })
            }
        }
    }
}
