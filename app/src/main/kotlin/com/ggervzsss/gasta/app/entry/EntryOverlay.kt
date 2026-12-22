package com.ggervzsss.gasta.app.entry

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ggervzsss.gasta.app.*
import com.ggervzsss.gasta.ledger.*
import java.time.ZoneId

import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ggervzsss.gasta.app.presets.CategoryPicker
import com.ggervzsss.gasta.app.presets.QuickPanel
import com.ggervzsss.gasta.app.presets.QuickExpense
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

internal val planSaver = androidx.compose.runtime.saveable.Saver<Plan, String>(
    save = { kotlinx.serialization.json.Json.encodeToString(it) },
    restore = { kotlinx.serialization.json.Json.decodeFromString<Plan>(it) },
)

private enum class Dialog { Category, Note, Pay, Time, Drafts, NewDay }

@Composable
fun EntryOverlay(
    model: GastaModel, drafts: DraftModel, home: Dashboard, busy: Boolean,
    onClose: () -> Unit, onManage: (Int?,String?) -> Unit, onBuy: (QuickExpense) -> Unit,
    onSetup: () -> Unit, onReserves: () -> Unit,
    history: Boolean = false,
) {
    val saved by drafts.state.collectAsStateWithLifecycle()
    // Retain only the final frame during the FAB's exit. The draft has already closed.
    var last by remember { mutableStateOf<Drafts?>(null) }
    val active = saved?.takeIf { it.working != null && it.generation == home.cursor.generation }
    val state = active ?: last ?: return
    if (active != null) SideEffect { last = active }
    val draft = state.working ?: return
    val accepting = active != null && !busy
    var backMotion by remember { mutableFloatStateOf(0f) }
    var dialog by rememberSaveable { mutableStateOf<Dialog?>(null) }
    val pager = rememberPagerState(initialPage = if (history || state.quick) 0 else 1) { if (history) 1 else 2 }
    val scope = rememberCoroutineScope()
    val quick = !history && pager.currentPage == 0
    LaunchedEffect(pager.settledPage) {
        val current = drafts.state.value ?: return@LaunchedEffect
        if (current.working != null) drafts.update(current.copy(quick = !history && pager.settledPage == 0))
    }
    val position = home.position
    val catalog = position.catalog
    fun change(value: ManualDraft) {
        val current = drafts.state.value ?: return
        if (accepting && current.working?.id == draft.id) drafts.update(current.copy(working = value))
    }
    val close = { dialog = null }
    val exit = { if (accepting) onClose() }
    PredictiveBackHandler(enabled = active != null && dialog == null) { events ->
        try {
            events.collect { backMotion = it.progress }
            exit()
        } finally { backMotion = 0f }
    }
    val cents = runCatching { calculate(draft.expression).cents }.getOrNull()
    val purchase = cents?.takeIf { it > 0 }?.let { runCatching { draft.plan.purchase(it, draft.category) }.getOrNull() }
    val primary = draft.plan.primary ?: CASH
    val source = if (draft.plan.people.isNotEmpty() || draft.plan.portions.isNotEmpty()) "Split payment" else position.label(primary)
    val time = draft.at?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d · h:mm a")) } ?: "Now"
    val prior = draft.at?.let { budgetDay(Instant.ofEpochMilli(it)).toString() }?.takeIf { it < home.today }
    var reconciliation by remember { mutableStateOf<ClosedDayChange?>(null) }
    var preview by remember { mutableStateOf<Pair<Command,Commit>?>(null) }
    val paymentOptions = prior?.let { position.copy(cashDay = it,cash = 0,reserves = emptyMap()) } ?: position
    val problem = if (prior != null) null else purchase?.sources?.entries?.firstOrNull { (id, cents) ->
        when (id) {
            CASH -> !home.active || cents > position.available
            else -> position.accounts[id]?.let { it.archived || cents > it.balance } != false
        }
    }
    val hint = when {
        prior != null -> "Review earlier budget · $prior"
        problem?.key == CASH && !home.active -> "Choose an account in Pay from"
        problem != null -> {
            val balance = if (problem.key == CASH) position.available else position.accounts[problem.key]?.takeUnless { it.archived }?.balance
            if (balance == null) "Choose another source"
            else money(balance) + " available · Short by " + money(problem.value - balance)
        }
        cents != null && cents > 0 && purchase == null -> "Review payment amounts"
        purchase != null && purchase.sources.size != 1 -> "My share · " + money(purchase.personal)
        primary == CASH && !home.active -> "Choose an account in Pay from"
        primary !in position.accounts && primary != CASH -> "Choose another source"
        else -> {
            val after = position.balance(primary) - (purchase?.sources?.get(primary) ?: 0L)
            if (after < 0) "Short by " + money(-after)
            else (if (purchase == null) "Available · " else "After · ") + money(after)
        }
    }
    fun save(cmd: Command) {
        model.submit(cmd) { drafts.update(state.copy(working = null, quick = false, quickOperation = null)) }
    }
    fun review(cmd: Command) {
        model.launchChecked { preview = cmd to model.store.preview(cmd) }
    }
    fun submit() {
        if (!accepting || purchase == null || drafts.state.value?.working?.id != draft.id) return
        if (draft.day != home.today) { dialog = Dialog.NewDay; return }
        val e = model.entry(purchase, draft.note, draft.at ?: model.clock.millis())
        val cmd = home.command(add = listOf(e), id = draft.id)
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
    Surface(Modifier.fillMaxSize().then(blocking).graphicsLayer {
        scaleX = 1f - 0.085f * backMotion
        scaleY = scaleX
        translationY = size.height * backMotion * 0.035f
        shape = androidx.compose.foundation.shape.RoundedCornerShape((28 * backMotion).dp)
        clip = backMotion > 0
    }) {
        Column(Modifier.systemBarsPadding().imePadding()) {
            Top(if (quick) "Quick Add" else "Manual Entry", exit) {
                if (!quick && !draft.dirty && state.saved.isNotEmpty())
                    TextButton({ dialog = Dialog.Drafts }) { Text("Resume draft") }
                else if (!quick) TextButton({ change(ManualDraft(home.today)) }) { Text("Clear") }
            }
            if (!history) Surface(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.extraLarge) {
                Row(Modifier.fillMaxWidth().padding(3.dp)) {
                    listOf("Quick Add", "Manual Entry").forEachIndexed { index, label ->
                        val selected = pager.currentPage == index
                        TextButton(
                            onClick = { scope.launch { pager.animateScrollToPage(index) } },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.textButtonColors(
                                containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                                contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        ) { Text(label) }
                    }
                }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { page ->
                if (!history && page == 0) QuickPanel(position, onBuy, onManage, onSetup, onReserves, busy, Modifier.fillMaxSize())
                else ManualPanel(draft.expression, { change(draft.copy(expression = it)) }, hint,
                    catalog.category(draft.category)?.name, draft.note, source, time,
                    { dialog = Dialog.Category }, { dialog = Dialog.Note }, { dialog = Dialog.Pay },
                    { dialog = Dialog.Time }, ::submit, purchase != null && problem == null, busy, Modifier.fillMaxSize())
            }
        }
    }
    if (active == null) return
    reconciliation?.let {
        ClosedDayPanel(model, home, it, { reconciliation = null }) { cmd ->
            reconciliation = null
            review(cmd)
        }
    }
    preview?.let { (cmd, outcome) ->
        Panel("Earlier expense", { preview = null }) {
            val earlier = cmd.add.single { it.action is Purchase }
            val action = earlier.action as Purchase
            Text(earlier.day)
            Line("Receipt", money(action.cents))
            Line("My share", money(action.personal))
            action.sources.forEach { (key, value) -> Line(position.label(key), money(value)) }
            ChangedBalances(home, outcome)
            Primary("Confirm", !busy) { save(cmd) }
            TextButton({ preview = null }) { Text("Keep editing") }
        }
    }
    when (dialog) {
        null -> Unit
        Dialog.Category -> CategoryPicker(catalog, home.recent.mapNotNull { (it.entry.action as? Purchase)?.category }.distinct().take(3),
            draft.category, { change(draft.copy(category = it)); close() }, close)
        Dialog.Note -> Panel("Expense note", close) {
            var value by rememberSaveable { mutableStateOf(draft.note) }
            Input("Note", value, { value = it })
            Primary("Done") { change(draft.copy(note = value)); close() }
        }
        Dialog.Pay -> PlanPanel(paymentOptions, cents ?: 0L, draft.plan, close, historical = prior != null) { change(draft.copy(plan = it)); close() }
        Dialog.Time -> TimePanel(draft.at ?: model.clock.millis(), model.clock.millis(), close) {
            change(draft.copy(at = it, day = home.today)); close()
        }
        Dialog.NewDay -> Panel("Your budget day changed", close) {
            Choice("Use today", home.today) { change(draft.copy(day = home.today, at = null)); close() }
            Choice("Choose earlier time", draft.day) { dialog = Dialog.Time }
        }
        Dialog.Drafts -> Panel("Resume draft", close) {
            var discard by rememberSaveable { mutableStateOf<String?>(null) }
            state.saved.forEach { item ->
                Choice(item.note.ifBlank { "Manual expense" }, item.expression + " · " + item.day) {
                    drafts.update(state.copy(working = item, saved = state.saved - item)); close()
                }
                TextButton({
                    if (discard == item.id) { drafts.update(state.copy(saved = state.saved - item)); close() }
                    else discard = item.id
                }) { Text(if (discard == item.id) "Confirm discard" else "Discard") }
            }
        }
    }
}

@Composable
fun TimePanel(at: Long, now: Long, dismiss: () -> Unit, save: (Long) -> Unit) {
    val zone = ZoneId.systemDefault()
    val format = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm").withResolverStyle(java.time.format.ResolverStyle.STRICT)
    var text by rememberSaveable { mutableStateOf(Instant.ofEpochMilli(at).atZone(zone).format(format)) }
    val instant = runCatching { LocalDateTime.parse(text, format).atZone(zone).toInstant() }.getOrNull()
    Panel("Expense time", dismiss) {
        Input("YYYY-MM-DD HH:mm", text, { text = it })
        Text(zone.id)
        if (instant != null) Line("Budget day", budgetDay(instant).toString())
        Primary("Use this time", instant != null && instant.toEpochMilli() <= now) { save(instant!!.toEpochMilli()) }
    }
}

@Composable
fun PlanPanel(pos: Position, cents: Long, initial: Plan, dismiss: () -> Unit, historical: Boolean = false, apply: (Plan) -> Unit) {
    var plan by rememberSaveable(stateSaver = planSaver) { mutableStateOf(initial) }
    var split by rememberSaveable { mutableStateOf(plan.portions.isNotEmpty()) }
    var person by rememberSaveable { mutableStateOf(false) }
    Panel("Pay from", dismiss) {
        fun select(key: String) { plan = plan.copy(primary = key, portions = plan.portions - key) }
        if (historical) {
            Text("Gasta checks balances at the original purchase time before posting.")
            Choice("Daily cash", pos.cashDay.orEmpty(), plan.primary == CASH) { select(CASH) }
            pos.accounts.forEach { (id,a) -> Choice(a.name, selected = plan.primary == id) { select(id) } }
        } else BalancePicker(pos, plan.primary, ::select)
        if (cents > 0) {
            TextButton({ split = !split }) { Text(if (split) "Hide sources" else "Split payment") }
            if (split) {
                Text("The selected balance pays the remainder.")
                (listOf(CASH).filter { pos.cashDay != null } + pos.accounts.filterValues { !it.archived }.keys)
                    .filterNot { it == plan.primary }.forEach { id ->
                        Input(pos.label(id), plan.portions[id].orEmpty(), {
                            plan = plan.copy(portions = if (it.isBlank()) plan.portions - id else plan.portions + (id to it))
                        }, true)
                    }
            }
            plan.people.forEach { p ->
                fun update(part: Part) { plan = plan.copy(people = plan.people.map { if (it.id == p.id) part else it }) }
                Text(p.role.label, style = MaterialTheme.typography.titleMedium)
                Input("Name", p.name, { update(p.copy(name = it)) })
                Input("Amount (₱)", p.amount, { update(p.copy(amount = it)) }, true)
                TextButton({ plan = plan.copy(people = plan.people - p) }) { Text("Remove person") }
            }
            TextButton({ person = !person }) { Text("Add person") }
            if (person) Role.entries.forEach { role ->
                Choice(role.label) { plan = plan.copy(people = plan.people + Part(role)); person = false }
            }
            val result = runCatching { plan.purchase(cents, null) }
            result.getOrNull()?.let { purchase ->
                purchase.sources.forEach { (id, amount) -> Line(pos.label(id), money(amount)) }
                if (plan.people.isNotEmpty()) {
                    Line("My share", money(purchase.personal))
                    Line("I pay", money(purchase.sources.values.total()))
                }
            } ?: Text(result.exceptionOrNull()?.message ?: "Check amounts")
            Primary("Done", result.isSuccess) { apply(plan) }
        } else Primary("Done") { apply(plan) }
    }
}
