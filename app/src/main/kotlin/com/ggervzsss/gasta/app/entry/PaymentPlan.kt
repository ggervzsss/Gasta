package com.ggervzsss.gasta.app.entry

import com.ggervzsss.gasta.app.accounts.orderedAccounts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.accounts.AccountChoice
import com.ggervzsss.gasta.app.accounts.AccountPreview
import com.ggervzsss.gasta.app.settings.LocalPreferences
import kotlinx.coroutines.CancellationException
import com.ggervzsss.gasta.app.design.*
import com.ggervzsss.gasta.ledger.*

private enum class Step { Payment, Sources, Accounts, Amount, Person, Held }

@Composable
internal fun rememberPeople(store: LedgerStore?, home: Dashboard?, before: Long?, active: Boolean): List<Purchase> {
    if (store == null || !LocalPreferences.current.peopleSuggestions) return emptyList()
    val sample = remember(store, home?.cursor?.generation, home?.cursor?.revision, home?.today, before) {
        mutableStateOf<List<Purchase>?>(null)
    }
    if (active && sample.value == null) LaunchedEffect(sample) {
        try {
            sample.value = store.sharedPurchases(before ?: Long.MAX_VALUE)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // Name entry is still available without history.
        }
    }
    return sample.value.orEmpty()
}

@Composable
internal fun recentNames(sample: List<Purchase>, plan: Plan, role: Role): List<String> {
    if (!LocalPreferences.current.peopleSuggestions) return emptyList()
    val names = remember(sample, role) {
        sample.recentNames {
            when (role) {
                Role.Treat -> it.treated
                Role.Advance -> it.advanced
                Role.Contribution -> it.contributions
                Role.Borrow -> it.borrowed
                Role.TreatReceived -> it.treatsReceived
            }
        }
    }
    return (plan.people.map { it.name } + names).distinctBy(::personKey)
}

@Composable
fun PlanPanel(
    pos: Position, cents: Long, initial: Plan, dismiss: () -> Unit,
    historical: Boolean = false, store: LedgerStore? = null, balancesOnly: Boolean = false,
    suggestedAccount: String? = null, before: Long? = null, home: Dashboard? = null, apply: (Plan) -> Unit,
) {
    var heldAccount by rememberSaveable { mutableStateOf("") }
    val active = pos.cashDay != null
    val accounts = pos.orderedAccounts().filterValues { historical || !it.archived }
    val total = cents.coerceAtLeast(0L)
    var plan by rememberSaveable(stateSaver = planSaver) { mutableStateOf(initial.forSplit(total, active)) }
    val fullPayer = initial.funders.singleOrNull()?.takeIf {
        it.role.canCoverAll && (initial.fullAmount || it.amount.cents() == total && initial.portions.isEmpty())
    }
    var split by rememberSaveable {
        mutableStateOf(balancesOnly || initial.portions.isNotEmpty() || fullPayer == null && initial.funders.isNotEmpty())
    }
    var step by rememberSaveable { mutableStateOf(Step.Payment) }
    val sample = rememberPeople(store, home, before, step == Step.Person)
    var balance by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var role by rememberSaveable { mutableStateOf(Role.Borrow) }
    val used = plan.portions.keys + listOfNotNull(plan.primary)
    val available = if (split) accounts.filterKeys { it !in used } else accounts
    val selected = initial.primary.takeIf { fullPayer == null && initial.portions.isEmpty() && initial.funders.isEmpty() }
    fun update(next: Plan) {
        plan = next
        step = Step.Payment
    }
    fun amount(id: String) {
        balance = id
        step = Step.Amount
    }
    fun person(type: Role, id: String?) {
        role = type
        editing = id
        step = Step.Person
    }
    val title = when (step) {
        Step.Held -> "Pay from"
        Step.Payment -> "Payment"
        Step.Sources -> "Add source"
        Step.Accounts -> "Choose account"
        Step.Amount -> if (balance == CASH) "Daily budget" else pos.label(requireNotNull(balance))
        Step.Person -> role.label
    }
    val previous = when (step) {
        Step.Held -> if (split) Step.Payment else Step.Accounts
        Step.Payment -> null
        Step.Sources -> Step.Payment
        Step.Accounts -> if (split) Step.Sources else Step.Payment
        Step.Person -> if (split && editing == null) Step.Sources else Step.Payment
        Step.Amount -> when (balance) {
            in used -> Step.Payment
            CASH -> Step.Sources
            else -> Step.Accounts
        }
    }
    Panel(title, dismiss, scrollKey = step to split, stepBack = previous?.let { { step = it } }) {
        val finish = sheetFinish()
        fun select(value: Plan) = finish { apply(value) }
        fun single(id: String) = select(Plan(id, people = initial.recipients))
        when (step) {
            Step.Held -> FundSource(pos, heldAccount, total, if (split) plan else initial, historical, split,
                select = ::select, update = ::update)
            Step.Accounts -> AccountChoices(pos, available, selected, historical) { id ->
                if (!balancesOnly && !split && pos.funds.values.any { id in it.balances && (historical || !it.completed && it.at(id) > 0) }) {
                    heldAccount = id
                    step = Step.Held
                } else if (split) amount(id) else single(id)
            }
            Step.Amount -> {
                val id = requireNotNull(balance)
                val base = plan.removeSource(id, null)
                val remaining = total - (base.fixedTotal() ?: total)
                SourceEditor(plan.portions[id], remaining, total, id == plan.primary, base.primary == null,
                    if (id in used) ({ update(base) }) else null) { value, auto ->
                    update(plan.setBalance(id, value, auto))
                }
            }
            Step.Person -> {
                val original = if (split) plan.funders.find { it.id == editing } else fullPayer?.takeIf { it.role == role }
                val base = plan.removeSource(null, editing)
                FundingPerson(role, original, split, total, total - (base.fixedTotal() ?: total),
                    recentNames(sample, plan, role), base.funders, { update(base) }) { part ->
                    if (split) update(base.copy(people = base.people + part))
                    else select(Plan(null, people = initial.recipients + part, fullAmount = true))
                }
            }
            Step.Payment, Step.Sources -> {
                val adding = step == Step.Sources
                ProtectSheetChanges(!adding && plan != initial.forSplit(total, active))
                if (!adding) {
                    OptionStrip(listOf("One source", "Split"), if (split) 1 else 0) { split = it == 1 }
                    if (historical) Text("Balances are checked at the original purchase time.")
                }
                if (split && !adding) {
                    SplitSummary(pos, plan, total, { step = Step.Sources }, ::amount,
                        { person(it.role, it.id) }, {
                            heldAccount = plan.held?.account.orEmpty()
                            step = Step.Held
                        }, ::select)
                } else {
                    if (!adding && (initial.portions.isNotEmpty() || initial.funders.isNotEmpty() && fullPayer == null))
                        Text("Choosing one source replaces the split. Paid for someone stays unchanged.")
                    if (active && (!adding || CASH !in used)) {
                        Choice("Daily budget", if (historical) pos.cashDay.orEmpty() else money(pos.available) + " available",
                            !adding && selected == CASH, leading = { Illustration(R.drawable.art_wallet) }) {
                            if (adding) amount(CASH) else single(CASH)
                        }
                    }
                    if (available.isNotEmpty()) {
                        val current = if (adding) null else available[selected]
                        Choice("Account", current?.name ?: "Bank, e-wallet or cash wallet", current != null,
                            leading = { if (current != null) AccountPreview(current) else Illustration(R.drawable.art_deposit) }) {
                            step = Step.Accounts
                        }
                    }
                    if (adding && !balancesOnly && plan.held == null) {
                        for ((id, account) in accounts) {
                            if (pos.funds.values.none { id in it.balances && (historical || it.at(id) > 0) }) continue
                            Choice("Held funds · " + account.name, leading = { Illustration(R.drawable.art_shield) }) {
                                heldAccount = id
                                step = Step.Held
                            }
                        }
                    }
                    if (!adding && !split && !historical && suggestedAccount != null &&
                        initial.held == null && suggestedAccount != selected && suggestedAccount in available &&
                        initial.portions.isEmpty() && initial.funders.isEmpty()) {
                        AccountSuggestion("payment account", pos.label(suggestedAccount)) { single(suggestedAccount) }
                    }
                    if (!balancesOnly) {
                        val payer = fullPayer.takeUnless { adding }
                        val loan = payer?.takeIf { it.role == Role.Borrow }
                        val treat = payer?.takeIf { it.role == Role.TreatReceived }
                        Choice("Borrowed", loan?.name ?: "I’ll pay someone back", loan != null,
                            leading = { Illustration(R.drawable.art_menu_loans) }) { person(Role.Borrow, null) }
                        Choice("Treat for me", treat?.name ?: "Someone paid for me", treat != null,
                            leading = { Illustration(R.drawable.art_treat) }) { person(Role.TreatReceived, null) }
                    }
                    if (adding && !balancesOnly) Choice("Contribution", "Someone paid their part",
                        leading = { Illustration(R.drawable.art_menu_groups) }) { person(Role.Contribution, null) }
                }
            }
        }
    }
}

@Composable
private fun AccountChoices(pos: Position, accounts: Map<String, Account>, selected: String?, historical: Boolean, choose: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    SearchField(query, "Search accounts") { query = it }
    val matches = accounts.filterValues { it.name.contains(query.trim(), ignoreCase = true) }
    if (matches.isEmpty()) Text("No matching accounts")
    matches.forEach { (id, account) ->
        AccountChoice(account, if (historical) "" else if (pos.held(id) > 0) money(pos.spendable(id)) + " yours" else money(account.balance), id == selected) { choose(id) }
    }
}
