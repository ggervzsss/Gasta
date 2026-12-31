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
import androidx.compose.ui.platform.LocalDensity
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
import com.ggervzsss.gasta.app.accounts.inDisplayOrder
import com.ggervzsss.gasta.app.accounts.StatementScreen
import com.ggervzsss.gasta.app.accounts.LocalAccountTransition
import com.ggervzsss.gasta.app.accounts.AccountTransition
import com.ggervzsss.gasta.app.accounts.statementTransitions
import com.ggervzsss.gasta.app.analytics.ReportScreen
import com.ggervzsss.gasta.app.budget.*
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.entry.DraftModel
import com.ggervzsss.gasta.app.entry.EntryOverlay
import com.ggervzsss.gasta.app.groups.GroupsScreen
import com.ggervzsss.gasta.app.guide.*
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

private enum class Sheet { Budget, Menu, Log, Setup, Add, Decrease, Transfer, Receipt }

@Composable
internal fun GastaNavigation(model: GastaModel, home: Dashboard, style: Appearance, busy: Boolean, flying: Boolean,
    progress: GuideProgress, statementVisible: (Boolean) -> Unit = {}) {
    val stack = rememberNavBackStack(Home)
    var bankHeader by remember { mutableStateOf(false) }
    SideEffect { statementVisible(bankHeader) }
    var transferFrom by rememberSaveable { mutableStateOf<String?>(null) }
    var transferTo by rememberSaveable { mutableStateOf<String?>(null) }
    var reviewed by rememberSaveable(stateSaver = historyFilterSaver) { mutableStateOf(HistoryFilter()) }
    var historyDay by rememberSaveable { mutableStateOf<String?>(null) }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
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
    // Only the first destination can launch from the dock or a shortcut. Keep
    // its origin through deeper pages and until Home finishes returning.
    var launch by rememberSaveable { mutableStateOf(PageOrigin.Parent) }
    fun push(page: NavKey, source: PageOrigin) {
        snacks.currentSnackbarData?.dismiss()
        if (page is Funds) {
            transferFrom = page.from
            transferTo = page.to
            sheet = Sheet.Transfer
            return
        }
        val fromLog = sheet == Sheet.Log
        dismiss()
        // Overlap the selected destination's read with its entrance. Opening
        // the menu alone should never trigger all the reports and statements.
        when (page) {
            Accounts -> home.position.inDisplayOrder(style.accountOrder).entries.firstOrNull { !it.value.archived }
                ?.let { model.statements.prepare(home, it.key) }
            Loans, Bills -> model.loans.prepare(home, Unit)
            Reports -> {
                val today = java.time.LocalDate.parse(home.today)
                model.reports.prepare(home, ReportUnit.Month.period(today, today))
            }
        }
        if (page == History) {
            historyDay = null
            reviewed = HistoryFilter()
            // Only direct Home launches open today. The log supplies its own
            // date and reclassification opens a filtered search.
            if (stack.last() == Home && !fromLog) model.history.prepare(home)
        }
        if (stack.last() == Home) launch = source
        stack.add(page)
    }
    fun open(page: NavKey) = push(page, PageOrigin.Parent)
    fun dock(page: NavKey) = push(page, PageOrigin.Dock)
    fun show(which: Sheet) {
        snacks.currentSnackbarData?.dismiss()
        sheet = which
    }
    // A full Home log can represent hundreds of entries. Only warm one
    // bounded page for these days, never on startup or in Battery Saver.
    if (sheet == Sheet.Menu && home.recent.size >= 40 && !powerSaver()) {
        LaunchedEffect(home.cursor.generation, home.cursor.revision, home.today) { model.history.prepare(home) }
    }
    val notification by model.notificationTarget.collectAsStateWithLifecycle()
    fun details(id: String) {
        receipt = id
        show(Sheet.Receipt)
    }
    ReminderNavigation(model, home, notification, snacks,
        ready = draftState != null && !busy, blocked = editor || sheet != null || stack.last() != Home,
        open = { push(it, if (it is Statement) PageOrigin.DirectStatement else PageOrigin.Shortcut) }, details = ::details,
        behindSheet = { push(it, PageOrigin.SheetParent) },
        adjust = { add -> if (home.active) show(if (add) Sheet.Add else Sheet.Decrease) })

    fun buy(expense: QuickExpense) {
        val operation = draftState?.quickOperation ?: newId()
        model.recordQuickExpense(home, expense, operation, ::details) {
            if (stack.last() is Presets || stack.last() is SetAside) back()
            val current = drafts.state.value
            if (editor && current?.quickOperation == operation) {
                drafts.update(current.copy(quickOperation = newId(), quickTime = null))
            }
        }
    }

    // Home leaves composition on page changes. Its current trip belongs to this stack.
    val motion = rememberHomeMotion(visible = !editor && stack.last() == Home, enabled = !flying)
    val tour = tourFor(stack.last(), editor)?.takeIf {
        progress.pending(it) && !flying && notification == null && sheet == null && draftState != null
    }
    val guide = remember(tour) { tour?.let(::PageGuide) }
    CompositionLocalProvider(LocalGuide provides guide, LocalFeedbackHost provides feedbackHost, LocalBankHeader provides bankHeader,
        LocalHeaderVisibility provides motion?.header,
        LocalEntryMotion provides motion.takeIf { editor && stack.last() == Home }) {
        Box(Modifier.fillMaxSize()) {
            val direct = launch == PageOrigin.DirectStatement || launch == PageOrigin.SheetParent
            val pages = entryProvider<NavKey> {
                entry<Home> {
                    Box(if (editor) Modifier.clearAndSetSemantics {} else Modifier) {
                        HomeScreen(
                            home, style.budgetMasked,
                            onMask = { model.toggleBudgetAmounts() },
                            onSettings = { push(Settings, PageOrigin.Shortcut) }, budgetForm = { StartBudget(model, home, busy) },
                            onAdd = { show(Sheet.Add) }, onDecrease = { show(Sheet.Decrease) },
                            onTransfer = { open(Funds(CASH, null)) },
                            onHistory = { open(History) }, onLog = { show(Sheet.Log) }, onReceipt = ::details,
                            onBudget = { show(Sheet.Budget) }, onReserves = { open(SetAside) },
                            onEntry = {
                                dismiss()
                                if (draftState?.generation == home.cursor.generation) drafts.open(home, model.clock.millis())
                                else model.launchChecked {
                                    drafts.load(home.cursor.generation)
                                    drafts.open(home, model.clock.millis())
                                }
                            },
                            onAccounts = { dock(Accounts) },
                            onMenu = { show(Sheet.Menu) }, menuOpen = sheet == Sheet.Menu,
                            onDismissMenu = dismiss,
                            onDestination = ::dock,
                            motion = motion,
                            entryModifier = Modifier.onGloballyPositioned { origin = it.boundsInRoot() },
                        )
                    }
                    // EntryOverlay retains its last, inert frame after drafts.close().
                    // Fade that frame with Home. On an interrupted return, drop it
                    // immediately instead of starting a second reveal animation.
                    var handingOff by remember { mutableStateOf(false) }
                    if (handingOff && stack.last() == Home) {
                        SideEffect { handingOff = false }
                    } else EntryLayer(editor || handingOff, origin) { preview ->
                        EntryOverlay(model, drafts, home, busy, preview,
                            onClose = drafts::close, onPin = { slot -> open(Presets(slot)) },
                            onBuy = ::buy, onSetup = { show(Sheet.Setup) }, onReserves = { open(SetAside) },
                            navigate = { page ->
                                handingOff = true
                                drafts.close()
                                dock(page)
                            })
                    }
                }
                entry<SetAside> {
                    SetAsideScreen(home, model, busy, back, { show(Sheet.Setup) }, ::buy)
                }
                entry<Accounts> {
                    AccountsScreen(home, model, back, { open(Statement(it)) }, { open(Funds(it, null)) }, ::details, { open(Held(it)) })
                }
                entry<Statement>(metadata = if (direct) emptyMap() else statementTransitions) { page ->
                    StatementScreen(page.id, home, model, back, { open(Funds(page.id, null)) }, ::details,
                        headerVisible = { bankHeader = it }, initialAction = page.operation, held = { open(Held(page.id)) })
                }
                entry<Held> { page ->
                    Box(if (editor) Modifier.clearAndSetSemantics {} else Modifier) {
                        com.ggervzsss.gasta.app.accounts.HeldScreen(page.account, page.fund, model, home, busy, back,
                            { open(Held(page.account, it)) }, ::details) { share ->
                            drafts.open(home, model.clock.millis(), held = share)
                        }
                    }
                    EntryLayer(editor, Rect.Zero) { preview ->
                        EntryOverlay(model, drafts, home, busy, preview,
                            onClose = drafts::close, onPin = { slot -> open(Presets(slot)) },
                            onBuy = ::buy, onSetup = { show(Sheet.Setup) }, onReserves = { open(SetAside) },
                            navigate = ::open, history = true)
                    }
                }
                entry<History> {
                    Box(if (editor) Modifier.clearAndSetSemantics {} else Modifier) {
                        HistoryScreen(home, model, back, ::details, historyDay, { day ->
                            val at = if (day == home.today) null else java.time.LocalDate.parse(day)
                                .atTime(12,0).atZone(MANILA).toInstant().toEpochMilli()
                            drafts.open(home, model.clock.millis(), at)
                        }, review = reviewed.takeIf { it.receiptIds.isNotEmpty() })
                    }
                    EntryLayer(editor, Rect.Zero) { preview ->
                        EntryOverlay(model, drafts, home, busy, preview,
                            onClose = drafts::close, onPin = { slot -> open(Presets(slot)) },
                            onBuy = ::buy, onSetup = { show(Sheet.Setup) }, onReserves = { open(SetAside) },
                            navigate = ::open, history = true)
                    }
                }
                entry<Reports> { ReportScreen(home, model, back, details = ::details) }
                entry<InsightReminder> { ReportScreen(home, model, back, fromReminder = true, details = ::details) }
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
                    }, back, busy, model, home, route.slot, route.edit, route.categories,
                        history = { filter -> open(History); reviewed = filter })
                }
            }
            val forward = if (LocalReducedMotion.current) 0 else if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
            val lift = with(LocalDensity.current) { 18.dp.roundToPx() }
            SharedTransitionLayout(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalAccountTransition provides
                    if (direct || forward == 0) null else remember(this) { AccountTransition(this) }) {
                    NavDisplay(
                        backStack = stack,
                        sharedTransitionScope = this,
                        modifier = Modifier.fillMaxSize(),
                        onBack = back,
                        transitionSpec = { launch.motion(targetState.previousEntries.size, forward, lift) },
                        popTransitionSpec = { launch.motion(initialState.previousEntries.size, forward, lift, back = true) },
                        // Follow Android's gesture progress directly, including reversal on cancellation.
                        predictivePopTransitionSpec = { launch.motion(initialState.previousEntries.size, forward, lift, back = true, predictive = true) },
                        entryProvider = pages,
                    )
                }
            }
            val editing = editor && (stack.last() == Home || stack.last() == History || stack.last() is Held)
            FeedbackWindow(when {
                editing && stack.last() == Home -> Modifier.align(Alignment.TopCenter)
                    .statusBarsPadding().displayCutoutPadding().padding(horizontal = 36.dp)
                editing -> Modifier.align(Alignment.TopStart).statusBarsPadding().displayCutoutPadding()
                else -> Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp)
            })
        }

        guide?.Show { stop ->
            model.updateGuides { it.copy(enabled = !stop, seen = it.seen + guide.tour.name) }
        }
        DayReview(model, home, guide == null && !flying && stack.last() == Home && draftState != null && !editor &&
            sheet == null && !busy && notification == null)
        when (sheet) {
            null -> Unit
            Sheet.Menu -> Unit // Anchored in Home alongside the gesture target.
            Sheet.Log -> TransactionLog(model, home, busy, dismiss) { day ->
                open(History)
                historyDay = day
            }
            Sheet.Budget -> BudgetPanel(model, home, busy, dismiss,
                reserve = { open(SetAside) }, transfer = { open(it) },
                setup = { show(Sheet.Setup) }, activity = { show(Sheet.Log) })
            Sheet.Setup -> SetupPanel(model, home, busy, dismiss)
            Sheet.Add, Sheet.Decrease -> AdjustPanel(model, home, sheet == Sheet.Add, busy, dismiss)
            Sheet.Transfer -> TransferPanel(home, model, Funds(transferFrom, transferTo), busy, dismiss)
            Sheet.Receipt -> ReceiptPanel(model, home, receipt, busy, dismiss)
        }
    }
}
