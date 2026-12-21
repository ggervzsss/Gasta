package com.ggervzsss.gasta.app

import android.content.Context
import com.ggervzsss.gasta.app.reminders.markVisible
import androidx.datastore.preferences.core.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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

data class Appearance(
    val mode: String = "System", val systemFont: Boolean = false, val masked: Boolean = false,
    val haptic: Boolean = true, val darkStart: String = "18:00", val darkEnd: String = "06:00",
) {
    fun darkAt(now: java.time.LocalTime): Boolean {
        val from = java.time.LocalTime.parse(darkStart)
        val until = java.time.LocalTime.parse(darkEnd)
        return if (from > until) now >= from || now < until else now >= from && now < until
    }
}

@HiltViewModel
class GastaModel @Inject constructor(
    val store: LedgerStore,
    val clock: Clock,
    @ApplicationContext private val context: Context,
) : ViewModel() {
    val notificationTarget = MutableStateFlow<String?>(null)
    private val prefs = context.preferences
    private val orderKey = stringPreferencesKey("accountOrder")
    val accountOrder = prefs.data.map { prefs ->
        prefs[orderKey]?.let { kotlinx.serialization.json.Json.decodeFromString<List<String>>(it) }.orEmpty()
    }.catch { emit(emptyList()) }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun orderAccounts(ids: List<String>) = launchChecked {
        prefs.edit { it[orderKey] = kotlinx.serialization.json.Json.encodeToString(ids) }
    }

    private val mask = booleanPreferencesKey("mask")
    private val haptic = booleanPreferencesKey("haptic")
    private val darkStart = stringPreferencesKey("darkStart")
    private val darkEnd = stringPreferencesKey("darkEnd")
    private val feedback = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val confirmed = feedback.asSharedFlow()
    private val font = booleanPreferencesKey("systemFont")
    private val mode = stringPreferencesKey("appearance")
    val appearance = prefs.data.map { Appearance(it[mode] ?: "System", it[font] ?: false, it[mask] ?: false,
        it[haptic] ?: true, it[darkStart] ?: "18:00", it[darkEnd] ?: "06:00") }
        .catch { errorMessage.value = "Could not read display preferences. Amounts are hidden."
            emit(Appearance(masked = true)) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val snapshot = MutableStateFlow<Dashboard?>(null)
    val home = snapshot.asStateFlow()
    val errorMessage = MutableStateFlow<String?>(null)
    private val saving = MutableStateFlow(false)
    val busy = saving.asStateFlow()
    private val reads = Mutex()

    init {
        launchChecked { store.revisions.collect { refresh() } }
        launchChecked {
            while (isActive) {
                val now = clock.instant()
                delay(Duration.between(now, nextBoundary(now)).toMillis().coerceAtLeast(1))
                refresh()
            }
        }
    }

    fun preferences(value: Appearance) = launchChecked {
        if (value.masked) context.getSystemService(android.app.NotificationManager::class.java).cancelAll()
        prefs.edit {
            it[mask] = value.masked
            it[font] = value.systemFont
            it[mode] = value.mode
            it[haptic] = value.haptic
            it[darkStart] = value.darkStart
            it[darkEnd] = value.darkEnd
        }
    }

    fun entry(action: Action, note: String = "", at: Long = clock.millis()): Entry {
        val saved = if (action is Purchase)
            action.copy(categorySnapshot = home.value?.position?.catalog?.category(action.category)) else action
        return Entry(saved, at, ZoneId.systemDefault().id, note = note.trim())
    }

    private suspend fun refresh() = reads.withLock { snapshot.value = store.home() }
    fun resume() {
        launchChecked {
            refresh()
            context.markVisible()
        }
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
        errorMessage.value = when (e) {
            is ArithmeticException -> "This amount is too large."
            is IllegalArgumentException -> e.message?.takeUnless { it == "Failed requirement." } ?: "Check the amounts and payment choices."
            else -> "Gasta couldn’t read or save your data. Reopen the ledger and check the latest activity."
        }
    }

    fun submit(command: Command, onSaved: () -> Unit) {
        if (!saving.compareAndSet(false, true)) return
        launchChecked {
            try {
                store.save(command)
                // Once Room commits, neither a UI callback nor a failed refresh makes this a failed save.
                if (appearance.value?.haptic == true) feedback.tryEmit(Unit)
                val notified = runCatching { onSaved() }.isSuccess
                val cleared = runCatching { context.getSystemService(android.app.NotificationManager::class.java).cancelAll() }.isSuccess
                try {
                    refresh()
                    if (!notified || !cleared) errorMessage.value =
                        "Saved. Reopen Gasta to review the updated activity. Do not enter it again."
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    errorMessage.value = "Saved. Reopen Gasta to refresh the balance. Do not enter it again."
                }
            } finally {
                saving.value = false
            }
        }
    }
}
