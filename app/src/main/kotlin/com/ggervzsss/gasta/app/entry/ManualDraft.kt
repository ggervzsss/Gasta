package com.ggervzsss.gasta.app.entry

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ggervzsss.gasta.app.design.cents
import com.ggervzsss.gasta.ledger.*
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
enum class Role(val label: String) {
    Borrow("Borrowed"), Advance("Lent"), Contribution("Contribution"), Treat("Treat"), TreatReceived("Treat for me");

    val canCoverAll get() = this == Borrow || this == TreatReceived
}

@Serializable
data class Part(val role: Role, val name: String = "", val amount: String = "", val id: String = newId())

@Serializable
data class Plan(
    val primary: String? = CASH,
    val portions: Map<String,String> = emptyMap(),
    val people: List<Part> = emptyList(),
    // Keep the original draft key for full-amount loans saved before received treats.
    @SerialName("borrowAll") val fullAmount: Boolean = false,
    // Zero in an editor means follow the expense amount. Only positive shares are posted.
    val held: HeldShare? = null,
) {
    fun purchase(cents: Long, category: String?): Purchase {
        require(cents > 0) { "Enter an expense amount." }
        val sources = portions.mapValues { parsePesos(it.value) }.toMutableMap()
        val parts = people.map {
            require(it.name.isNotBlank()) { "Enter each participant’s name." }
            val value = if (fullAmount && it.role.canCoverAll) cents else parsePesos(it.amount)
            it.role to PersonAmount(it.name.trim(), value, it.id)
        }
        require(parts.all { it.second.cents > 0 } && sources.values.all { it > 0 }) { "Enter positive shares." }
        fun shares(role: Role) = parts.filter { it.first == role }.map { it.second }
        val borrowed = shares(Role.Borrow)
        val contributed = shares(Role.Contribution)
        val received = shares(Role.TreatReceived)
        val advanced = shares(Role.Advance)
        val share = held?.let { if (it.cents == 0L) it.copy(cents = cents) else it }
        val assigned = (sources.values + listOf(share?.cents ?: 0L) + (borrowed + contributed + received).map { it.cents }).total()
        require(assigned <= cents) { "Payments exceed the receipt by ${money(assigned - cents)}." }
        val rest = cents - assigned
        if (rest > 0) {
            val key = requireNotNull(primary) { "Assign the remaining ${money(rest)}." }
            require(key !in sources)
            sources[key] = rest
        }
        require(advanced.map { it.cents }.total() <= sources.values.total()) { "Advances can only use your own payment." }
        val buy = Purchase(cents, sources, borrowed, contributed, advanced, category,
            treated = shares(Role.Treat), treatsReceived = received, held = share)
        require(buy.treated.map { it.cents }.total() <= buy.personal) { "Review the amount paid for others." }
        return buy
    }
}

@Serializable
data class ManualDraft(
    val day: String,
    val expression: String = "",
    val category: String? = null,
    val note: String = "",
    val at: Long? = null,
    val plan: Plan = Plan(),
    val id: String = newId(),
    val startedAt: Long? = null,
    val balances: Map<String, Long> = emptyMap(),
) {
    val hasDetails get() = expression.isNotEmpty() || category != null || note.isNotBlank() || plan != Plan()
    val dirty get() = hasDetails || at != null
}

@Serializable
data class Drafts(
    val generation: String,
    val working: ManualDraft?,
    val quick: Boolean = false,
    val quickOperation: String? = null,
    val quickTime: Long? = null,
    val initialTime: Long? = null,
) {
    val hasInput get() = quickTime != null || working?.let {
        it.at != initialTime || it.hasDetails
    } == true

    fun closed() = Drafts(generation, null)

    /** Recover only a still-open editor. A posted Quick Add must not replay or lose manual input. */
    suspend fun afterInterruption(committed: suspend (String) -> Boolean): Drafts = when {
        working == null || committed(working.id) -> closed()
        quickOperation == null || committed(quickOperation) -> copy(quickOperation = newId(), quickTime = null)
        else -> this
    }
}

// Older versions included a list of closed drafts. Never restore those into a new editor.
internal val sessionJson = Json { ignoreUnknownKeys = true }

private val Context.localDrafts by preferencesDataStore("unposted")
private val draftsKey = stringPreferencesKey("drafts")

private fun androidx.datastore.preferences.core.MutablePreferences.storeSession(next: Drafts) {
    if (next.working == null) remove(draftsKey) else this[draftsKey] = Json.encodeToString(next)
}

@HiltViewModel
class DraftModel @Inject constructor(
    @ApplicationContext context: Context,
    private val store: LedgerStore,
) : ViewModel() {
    private val disk = context.localDrafts
    private val writes = Mutex()
    val state = MutableStateFlow<Drafts?>(null)
    val failed = MutableStateFlow(false)

    suspend fun load(generation: String) {
        if (state.value?.generation == generation) return
        try {
            writes.withLock {
                val raw = disk.data.first()[draftsKey]
                val old = raw?.let { sessionJson.decodeFromString<Drafts>(it) }
                val valid = if (old == null || old.generation != generation) Drafts(generation, null)
                    else old.afterInterruption(store::committed)
                if (raw != null && raw != Json.encodeToString(valid)) disk.edit { it.storeSession(valid) }
                state.value = valid
                failed.value = false
            }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed.value = true }
    }

    // A launcher session must never overwrite the in-app working draft.
    private var temporary = false
    fun startWidget(home: Dashboard, now: Long, quick: Boolean, replace: Boolean = false) {
        if (!replace && state.value?.generation == home.cursor.generation) return
        temporary = true
        state.value = Drafts(home.cursor.generation, null)
        open(home, now)
        state.value = state.value?.copy(quick = quick)
    }

    fun update(next: Drafts) {
        if (state.value?.generation != next.generation) return
        state.value = next
        if (temporary) return
        viewModelScope.launch {
            try {
                writes.withLock {
                    if (state.value == next) disk.edit { it.storeSession(next) }
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { failed.value = true }
        }
    }

    fun open(home: Dashboard, now: Long, at: Long? = null, held: HeldShare? = null) {
        state.value?.takeIf { it.working == null && it.generation == home.cursor.generation }?.let {
            val draft = ManualDraft(home.today, at = at, startedAt = now, plan = if (held == null) Plan() else Plan(null, held = held)).reviewBalances(home.position)
            update(it.copy(working = draft, quick = false, quickOperation = newId(), initialTime = at))
        }
    }
    fun close() {
        val previous = state.value ?: return
        update(previous.closed())
    }
}
