package com.ggervzsss.gasta.app.entry

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import com.ggervzsss.gasta.app.GastaModel
import com.ggervzsss.gasta.app.settings.LocalPreferences
import com.ggervzsss.gasta.app.budget.ChangedBalances
import com.ggervzsss.gasta.app.budget.ClosedDayPanel
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.app.presets.CategoryPicker
import com.ggervzsss.gasta.app.loans.ApplyShare
import com.ggervzsss.gasta.app.loans.offsetTargets
import com.ggervzsss.gasta.app.presets.QuickExpense
import com.ggervzsss.gasta.app.presets.QuickPanel
import com.ggervzsss.gasta.app.presets.catalogIcon
import com.ggervzsss.gasta.ledger.*
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal val planSaver = androidx.compose.runtime.saveable.Saver<Plan, String>(
    save = { kotlinx.serialization.json.Json.encodeToString(it) },
    restore = { kotlinx.serialization.json.Json.decodeFromString<Plan>(it) },
)

private enum class Dialog { Category, Note, Pay, People, Time, NewDay, Balance, Offset }

@Composable
fun EntryOverlay(
    model: GastaModel, drafts: DraftModel, home: Dashboard, busy: Boolean,
    backPreview: Animatable<Float, AnimationVector1D>,
    onClose: () -> Unit, onPin: (Int) -> Unit, onBuy: (QuickExpense) -> Unit,
    onSetup: () -> Unit, onReserves: () -> Unit,
    navigate: (NavKey) -> Unit, history: Boolean = false,
    floating: Boolean = false,
) {
    val saved by drafts.state.collectAsStateWithLifecycle()
    // Retain only the final frame during the FAB's exit. The draft has already closed.
    var last by remember { mutableStateOf<Drafts?>(null) }
    val active = saved?.takeIf { it.working != null && it.generation == home.cursor.generation }
    val state = active ?: last ?: return
    if (active != null) SideEffect { last = active }
    val draft = state.working ?: return
    val accepting = active != null && !busy
    var dialog by rememberSaveable { mutableStateOf<Dialog?>(null) }
    val pager = rememberPagerState(initialPage = if (history || state.quick) 0 else 1) { if (history) 1 else 2 }
    // A widget Quick Add commit changes the operation once. Return to
    // the unfinished manual page without recreating its sheet or pager.
    if (floating) LaunchedEffect(state.quickOperation) {
        if (!state.quick && draft.dirty && pager.currentPage == 0) pager.scrollToPage(1)
    }
    val scope = rememberCoroutineScope()
    val quick = !history && pager.currentPage == 0
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(quick) {
        if (!quick) focus.clearFocus()
    }
    LaunchedEffect(pager.settledPage) {
        val current = drafts.state.value ?: return@LaunchedEffect
        if (current.working != null) drafts.update(current.copy(quick = !history && pager.settledPage == 0))
    }
    val position = home.position
    val catalog = position.catalog
    fun change(value: ManualDraft) {
        val current = drafts.state.value ?: return
        if (!accepting || current.working?.id != draft.id) return
        // Start the balance check on the first edit, after the previous save has refreshed Home.
        drafts.update(current.copy(working = if (draft.dirty) value else value.reviewBalances(position)))
    }
    val close = { dialog = null }
    var pendingExit by remember(draft.id) { mutableStateOf<(() -> Unit)?>(null) }
    fun leave(action: () -> Unit) {
        if (!accepting) return
        if (state.hasInput) pendingExit = action else action()
    }
    val exit = { leave(onClose) }
    PredictiveBackHandler(enabled = active != null && dialog == null && pendingExit == null) { events ->
        try {
            events.collect { if (accepting && !state.hasInput) backPreview.snapTo(it.progress.coerceIn(0f, 1f)) }
            exit()
        } catch (cancel: CancellationException) {
            scope.launch { backPreview.animateTo(0f, tween(150)) }
            throw cancel
        }
    }
    val calculation = remember(draft.expression) { evaluateAmount(draft.expression) }
    val (cents, purchase, prior, hint, canSubmit) = remember(draft, home) {
        draft.review(home, calculation.getOrNull()?.cents)
    }
    val assistance = if (!quick && active != null && LocalPreferences.current.expenseSuggestions)
        entrySuggestions(model, home, draft, cents) else EntryAssistance()
    val suggestions = assistance.fields
    val source = draft.plan.sourceLabel(position, purchase)
    val quickTime = state.quickTime
    val time = timeLabel(if (quick) quickTime else draft.at)
    var reconciliation by remember { mutableStateOf<ClosedDayChange?>(null) }
    var preview by remember { mutableStateOf<Pair<Command,Commit>?>(null) }
    val changedBalances = remember(draft.balances, position) { draft.changedBalances(position) }
    val oldDay = draft.day != home.today
    LaunchedEffect(draft.id, oldDay, quick, active != null) {
        if (!quick && active != null && oldDay && dialog == null) {
            if (draft.dirty) dialog = Dialog.NewDay
            else change(draft.copy(day = home.today, startedAt = model.clock.millis()).reviewBalances(position))
        }
    }
    val paymentOptions = prior?.let { position.copy(cashDay = it,cash = 0,reserves = emptyMap()) } ?: position
    fun save(cmd: Command) {
        model.submit(cmd) {
            preview = null
            val current = drafts.state.value ?: return@submit
            if (current.working?.id != draft.id) return@submit
            val next = if (history) null else ManualDraft(home.today, startedAt = model.clock.millis())
            drafts.update(current.copy(working = next, quickOperation = if (history) null else current.quickOperation))
        }
    }
    fun review(cmd: Command) {
        model.launchChecked { preview = cmd to model.store.preview(cmd) }
    }
    fun submit(offsets: List<Repay>? = null) {
        if (!accepting || !canSubmit || purchase == null || drafts.state.value?.working?.id != draft.id) return
        if (draft.day != home.today) { dialog = Dialog.NewDay; return }
        if (changedBalances.isNotEmpty() && prior == null) { dialog = Dialog.Balance; return }
        if (offsets == null && purchase.advanced.any { position.offsetTargets(it).isNotEmpty() }) {
            dialog = Dialog.Offset
            return
        }
        val e = model.entry(purchase, draft.note, draft.at ?: model.clock.millis())
        val cmd = home.command(add = listOf(e) + offsets.orEmpty().map { model.entry(it, at = e.at) }, id = draft.id)
        val adjustment = home.closedChange(cmd, null)
        when {
            adjustment == null -> save(cmd)
            adjustment.needed > 0 -> reconciliation = adjustment
            else -> review(cmd)
        }
    }
    val blocking = if (active != null) Modifier else Modifier.clearAndSetSemantics {}.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
    Surface(Modifier.fillMaxSize().padding(top = if (floating) 30.dp else 0.dp).then(blocking),
        color = if (floating) Color.Transparent else MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface) {
        EntryFrame(
            history = history, floating = floating, quick = quick, time = time, onTime = { dialog = Dialog.Time },
            close = exit, navigate = { leave { navigate(it) } },
            selectPage = { index -> scope.launch { pager.animateScrollToPage(index, animationSpec = tween(GastaMotion.PageOpen)) } },
        ) { reclaimed, keypad ->
            // A two-page editor always lands at an edge. Stretch after a fling looks like a second swipe.
            HorizontalPager(pager, Modifier.weight(1f), overscrollEffect = null,
                flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = tween(GastaMotion.PageBack)),
            ) { page ->
                if (!history && page == 0) {
                    // In the app these destinations cover the editor. A widget finishes its activity.
                    fun open(action: () -> Unit) = if (floating) leave(action) else action()
                    QuickPanel(position, onBuy, { slot -> open { onPin(slot) } },
                        { open(onSetup) }, { open(onReserves) }, busy, Modifier.fillMaxSize(), quickTime, review = floating)
                } else key(draft.id) {
                    ManualPanel(draft.expression, { change(draft.copy(expression = it)) }, hint,
                        catalog.category(draft.category)?.name, draft.note, source,
                        { dialog = Dialog.Category }, { dialog = Dialog.Note }, { dialog = Dialog.Pay },
                        { submit() }, canSubmit, busy, Modifier.fillMaxSize(),
                        catalog.category(draft.category)?.let { catalogIcon(it.icon) }, draft.plan,
                        { dialog = Dialog.People }, suggestions,
                        { change(draft.copy(note = it)) }, { change(draft.copy(category = it)) },
                        { note, kind -> change(draft.copy(note = note, category = kind)) },
                        reclaimed = reclaimed, keypadModifier = keypad, calculation = calculation)
                }
            }
        }
    }
    if (active == null) return
    pendingExit?.let { action ->
        DiscardExpense({ pendingExit = null }) {
            pendingExit = null
            if (accepting) action()
        }
    }
    reconciliation?.let {
        ClosedDayPanel(model, home, it, { reconciliation = null }) { cmd ->
            reconciliation = null
            preview = cmd
        }
    }
    preview?.let { (cmd, outcome) ->
        Panel("Earlier expense", { preview = null }) {
            val earlier = cmd.add.single { it.action is Purchase }
            val action = earlier.action as Purchase
            Text(earlier.day)
            Line("Receipt", money(action.cents))
            Line("My share", money(action.personal))
            action.held?.let { Line("Held · " + position.funds[it.fund]?.title, money(it.cents)) }
            action.sources.forEach { (key, value) -> Line(position.label(key), money(value)) }
            action.treatsReceived.forEach { Line("Treat from " + it.person, money(it.cents)) }
            ChangedBalances(home, outcome)
            Primary("Confirm", !busy) { save(cmd) }
            TextButton({ preview = null }) { Text("Keep editing") }
        }
    }
    when (dialog) {
        null -> Unit
        Dialog.Offset -> if (purchase != null) ApplyShare(purchase, home, model, busy, close) {
            close()
            submit(it)
        }
        Dialog.Category -> CategoryPicker(catalog, home.recent.mapNotNull { (it.entry.action as? Purchase)?.takeIf { buy -> buy.held == null }?.category },
            draft.category, { change(draft.copy(category = it)); close() }, close)
        Dialog.Note -> ExpenseNote(draft.note, suggestions.notes, close, assistance.complete) {
            change(draft.copy(note = it))
            close()
        }
        Dialog.People -> PaidForSomeone(draft.plan, cents ?: 0L, model.store, close, draft.at, home = home) {
            change(draft.copy(plan = it))
            close()
        }
        Dialog.Pay -> PlanPanel(paymentOptions, cents ?: 0L, draft.plan, close, historical = prior != null,
            store = model.store, suggestedAccount = assistance.account, before = draft.at, home = home) {
            change(draft.withPayment(it).reviewBalances(position))
            close()
        }
        Dialog.Time -> TimePanel((if (quick) quickTime else draft.at ?: draft.startedAt.takeIf { oldDay })
            ?: model.clock.millis(), model.clock.millis(), close, requiredDay = home.today.takeIf { quick }) {
            if (quick) drafts.update(state.copy(quickTime = it)) else change(draft.copy(at = it, day = home.today).reviewBalances(position))
            close()
        }
        Dialog.NewDay -> Panel("Your budget day changed", close) {
            val finish = sheetFinish()
            Text("Your expense hasn’t been saved. Choose which day should include it.")
            draft.earlierTime(home.today)?.let { earlier ->
                Choice("Keep earlier time", timeLabel(earlier) + " · " + budgetDay(Instant.ofEpochMilli(earlier))) {
                    finish {
                        change(draft.copy(day = home.today, at = earlier).reviewBalances(position))
                        close()
                    }
                }
            }
            Choice("Use today", home.today) {
                finish {
                    change(draft.copy(day = home.today, at = null, startedAt = model.clock.millis()).reviewBalances(position))
                    close()
                }
            }
            Choice("Choose earlier time", draft.day) { dialog = Dialog.Time }
        }
        Dialog.Balance -> Panel("Balances changed", close) {
            val finish = sheetFinish()
            DraftBalances(draft, position)
            Primary("Review expense") { finish { change(draft.reviewBalances(position)); close() } }
        }
    }
}

@Composable
internal fun DiscardExpense(keep: () -> Unit, discard: () -> Unit) {
    DiscardChanges(keep, "Discard expense?", discard)
}
