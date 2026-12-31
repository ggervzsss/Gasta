package com.ggervzsss.gasta.app

import android.content.Context
import androidx.datastore.preferences.core.*
import com.ggervzsss.gasta.app.widget.refreshWidgets
import com.ggervzsss.gasta.app.loans.LoanSnapshot
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ggervzsss.gasta.app.design.SaveNotice
import com.ggervzsss.gasta.app.guide.GuideProgress
import com.ggervzsss.gasta.app.design.savedMessage
import com.ggervzsss.gasta.app.reminders.AlertRoute
import com.ggervzsss.gasta.app.reminders.markVisible
import com.ggervzsss.gasta.app.reminders.Alerts
import com.ggervzsss.gasta.app.reminders.configure
import com.ggervzsss.gasta.app.reminders.readAlerts
import com.ggervzsss.gasta.app.settings.Appearance
import com.ggervzsss.gasta.app.settings.DisplayPreferences
import com.ggervzsss.gasta.ledger.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.Duration
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@HiltViewModel
class GastaModel @Inject constructor(
    val store: LedgerStore,
    val clock: Clock,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    private val pending = MutableStateFlow<AlertRoute?>(null)
    val notificationTarget = pending.asStateFlow()
    fun notifyRoute(route: AlertRoute) { pending.value = route }
    fun consumeRoute(route: AlertRoute) = pending.compareAndSet(route, null)

    private val prefs = context.preferences
    fun orderAccounts(ids: List<String>) = launchChecked {
        prefs.edit { it[DisplayPreferences.orderKey] = kotlinx.serialization.json.Json.encodeToString(ids) }
    }

    private val saved = MutableSharedFlow<SaveNotice>(extraBufferCapacity = 4)
    internal val notices = saved.asSharedFlow()
    private val error = MutableStateFlow<String?>(null)
    val errorMessage = error.asStateFlow()
    fun dismissError() { error.value = null }
    fun draftFailure() { error.value = "Unable to recover or store drafts. Check available storage." }

    internal val guides = prefs.data.map { GuideProgress.read(it) }
        .catch { emit(GuideProgress()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    internal fun updateGuides(change: (GuideProgress) -> GuideProgress) = launchChecked {
        prefs.edit { change(GuideProgress.read(it)).save(it) }
    }

    val appearance = prefs.data.map { DisplayPreferences.read(it) }
        .catch { error.value = "Could not read display preferences. Budget card amounts are hidden."
            emit(Appearance(budgetMasked = true, expenseSuggestions = false,
                spendingPatterns = false, spendingEstimates = false)) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val snapshot = MutableStateFlow<Dashboard?>(null)
    val home = snapshot.asStateFlow()
    // Only retain results for the current dashboard. Never persist them or warm every page at launch.
    internal val history = com.ggervzsss.gasta.app.history.DayReader(store, viewModelScope)
    internal val reports = ScreenReads<Period, Report>(viewModelScope, 3) { _, period -> store.report(period) }
    internal val statements = ScreenReads<String, List<Posted>>(viewModelScope, 6) { home, account ->
        store.read(Period("0001-01-01", home.today, account), 4)
    }
    internal val loans = ScreenReads<Unit, LoanSnapshot>(viewModelScope, 1) { home, _ ->
        LoanSnapshot(home, store.loanHistory(home.position))
    }
    private val saving = MutableStateFlow(false)
    val busy = saving.asStateFlow()
    private val organizing = MutableStateFlow(false)
    internal val organizingRecords = organizing.asStateFlow()
    private val reads = Mutex()

    // A failed Room read ends collection. Retry must restore ongoing updates
    // as well as the first snapshot, without adding another active collector.
    private var updates: Job? = null

    private fun observeLedger() {
        updates = launchChecked { store.revisions.collect { refresh() } }
    }

    init {
        observeLedger()
        launchChecked {
            while (isActive) {
                val now = clock.instant()
                delay(Duration.between(now, nextBoundary(now)).toMillis().coerceAtLeast(1))
                // A read failure on one boundary should not cancel future day changes.
                launchChecked { refresh() }.join()
            }
        }
    }

    fun toggleBudgetAmounts() = launchChecked {
        prefs.edit { it[DisplayPreferences.budgetMask] = it[DisplayPreferences.budgetMask] != true }
    }

    fun preferences(value: Appearance) = launchChecked {
        val previous = appearance.value?.theme
        prefs.edit { DisplayPreferences.write(it, value) }
        if (previous?.rendering() != value.theme.rendering()) context.refreshWidgets()
    }

    // Reopening Settings must wait for edits made just before Back.
    // Serialize the complete write, including the scheduler change.
    private val reminderWrites = Mutex()
    internal suspend fun reminders() = reminderWrites.withLock { context.readAlerts() }

    internal fun saveReminders(choice: Alerts, failed: (Alerts) -> Unit) = launchChecked {
        reminderWrites.withLock {
            try {
                context.configure(choice)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                error.value = "Couldn’t apply reminders. Check your settings and try again."
                failed(context.readAlerts())
            }
        }
    }

    fun entry(action: Action, note: String = "", at: Long = clock.millis()): Entry {
        val saved = if (action is Purchase)
            action.copy(categorySnapshot = home.value?.position?.catalog?.category(action.category)) else action
        return Entry(saved, at, ZoneId.systemDefault().id, note = note.trim())
    }

    private suspend fun refresh() = reads.withLock {
        val old = snapshot.value
        // A save and its Room invalidation often arrive together. Check inside
        // the lock, including restores at an equal revision and the 4 AM rollover.
        if (old != null && store.current(old)) return@withLock
        val next = store.home()
        history.reset()
        reports.reset(next)
        statements.reset(next)
        loans.reset(next)
        snapshot.value = next
        if (old?.cursor?.revision != next.cursor.revision || old.cursor.generation != next.cursor.generation ||
            old.today != next.today) {
            // A launcher failure must never turn a committed expense into a failed save.
            try { context.refreshWidgets() } catch (_: RuntimeException) { return@withLock }
        }
    }
    fun resume() = launchChecked {
        if (updates?.isActive != true) observeLedger()
        else if (snapshot.value != null) refresh()
        context.markVisible()
    }

    fun launchChecked(block: suspend CoroutineScope.() -> Unit) = viewModelScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            showError(e)
        }
    }

    fun showError(e: Exception) {
        error.value = when (e) {
            is ArithmeticException -> "This amount is too large."
            is IllegalArgumentException -> e.message?.takeUnless { it == "Failed requirement." } ?: "Check the amounts and payment choices."
            else -> "Gasta couldn’t read or save your data. Reopen the ledger and check the latest activity."
        }
    }

    fun submit(command: Command, onSaved: () -> Unit) =
        submitWithNotice(command, SaveNotice(command.savedMessage()), onSaved)

    internal fun submitWithNotice(command: Command, notice: SaveNotice, onSaved: () -> Unit) {
        submitChange(command, notice, false, onSaved)
    }

    internal fun organize(command: Command, original: Posted, onSaved: () -> Unit) {
        val cursor = home.value?.cursor
        val lightweight = cursor != null && command.organizationChange(cursor, original) != null
        submitChange(command, SaveNotice(command.savedMessage()), lightweight, onSaved)
    }

    private fun submitChange(command: Command, notice: SaveNotice, quiet: Boolean, onSaved: () -> Unit) {
        if (!saving.compareAndSet(false, true)) return
        organizing.value = quiet
        launchChecked {
            try {
                try {
                    store.save(command)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val applied = try {
                        store.confirmed(command)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        error.value = "Couldn’t confirm the save. Check History before entering it again."
                        return@launchChecked
                    }
                    if (!applied) throw e
                }
                // Once Room commits, neither a UI callback nor a failed refresh makes this a failed save.
                // Return to the list with its new contents, never a briefly reappearing row.
                val notified = quiet || runCatching { onSaved() }.isSuccess
                val cleared = runCatching { context.getSystemService(android.app.NotificationManager::class.java).cancelAll() }.isSuccess
                try {
                    refresh()
                    if ((quiet && runCatching { onSaved() }.isFailure) || !notified || !cleared) error.value =
                        "Saved. Reopen Gasta to review the updated activity. Do not enter it again."
                    else saved.emit(notice)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    error.value = "Saved. Reopen Gasta to refresh the balance. Do not enter it again."
                }
            } finally {
                saving.value = false
                organizing.value = false
            }
        }
    }
}
