package com.ggervzsss.gasta.ledger

/** Read only the earlier records needed to validate explicit links. */
interface Links {
    fun find(id: String): Posted?
    fun dependents(id: String): List<Posted>
}

data class Step(val position: Position, val effect: Effect)

class AccountShortfall(
    val accountId: String,
    val shortfall: Long,
    val receiptId: String,
    val day: String,
    name: String,
) : IllegalArgumentException("$name is short by ${money(shortfall)} on $day.")

internal class Posting(val entry: Entry, initial: Position, val links: Links, val legacySnapshot: Boolean) {
    var position = initial.on(entry.day)
    private var delta = emptyMap<String, Long>()

    fun apply(): Step {
        val effect = when (val a = entry.action) {
            is BundleLoans -> bundle(a)
            is SetLoanGroup -> setLoanGroup(a)
            is LabelLoans -> labelLoans(a)
            is LoanDates -> plan(a)
            is FundEntry -> postFund(a)
            is SetInterest -> setInterest(a)
            is InterestCredit -> creditInterest(a)
            is ChangeBill -> bill(a)
            is NoteItem -> postNoteItem(a)
            is OpenSheet, is Group, is GroupBuy, is GroupRefund, is Settlement -> shared(a)
            is ChangeCatalog -> {
                a.catalog.validate()
                position = position.copy(catalog = a.catalog)
                Effect()
            }
            is OpenAccount -> {
                require(a.name.isNotBlank() && a.cents >= 0) { "Enter a name and a valid opening balance." }
                require(entry.id !in position.accounts && entry.id != CASH)
                val opened = Account(a.name, a.kind, a.cents, issuer = a.issuer)
                opened.validateIdentity()
                account(entry.id, opened)
                delta = mapOf(entry.id to a.cents)
                Effect(opening = true)
            }
            is UpdateAccount -> {
                require(a.name.isNotBlank()) { "Enter an account name." }
                val old = requireNotNull(position.accounts[a.account]) { "Account unavailable." }
                require(!a.archived || position.held(a.account) == 0L) { "Move or settle held funds before archiving." }
                old.copy(name = a.name).validateIdentity()
                val interest = old.legacyStateAtEntry()
                account(a.account, old.copy(name = a.name, archived = a.archived,
                    interest = if (a.archived) interest?.copy(enabled = false) else interest))
                Effect()
            }
            is Start -> {
                require(position.cashDay == null) { "A budget already exists for this day." }
                require(a.fresh >= 0 && CASH !in a.sources)
                val moved = debit(a.sources)
                position = position.copy(cashDay = entry.day)
                val amount = Math.addExact(a.fresh, moved)
                if (amount > 0) change(CASH, amount)
                Effect(transfer = moved, income = a.fresh)
            }
            is Claim -> {
                require(a.fromDay < entry.day && a.cents > 0)
                val left = position.pending[a.fromDay] ?: 0L
                require(left >= a.cents) { "Only ${money(left)} is unassigned from ${a.fromDay}. Review the allocation." }
                val pending = if (a.cents == left) position.pending - a.fromDay
                              else position.pending + (a.fromDay to left - a.cents)
                position = position.copy(pending = pending)
                change(a.destination, a.cents)
                Effect(transfer = a.cents)
            }
            is Move -> {
                require(a.destination !in a.sources && a.sources.isNotEmpty()) { "Choose different balances." }
                val amount = debit(a.sources)
                change(a.destination, amount)
                Effect(transfer = amount)
            }
            is External -> {
                require(a.cents > 0)
                require((a.account == CASH) == (a.kind == FlowKind.Increase || a.kind == FlowKind.Decrease))
                val incoming = a.kind in listOf(FlowKind.Deposit, FlowKind.Interest, FlowKind.Increase)
                if (a.contributor != null) require(a.contributor.isNotBlank() &&
                    a.kind in setOf(FlowKind.Deposit, FlowKind.Increase))
                change(a.account, if (incoming) a.cents else -a.cents)
                Effect(income = if (a.contributor == null && (a.kind == FlowKind.Interest || a.kind == FlowKind.Increase)) a.cents else 0)
            }
            is Hold -> {
                require(a.cents > 0 && a.purpose.isNotBlank())
                require(a.preset == null || position.reserves.values.none { !it.released && it.preset == a.preset }) {
                    "Refill the existing reserve for this preset."
                }
                reserve(entry.id, Reserve(a.purpose, a.cents, a.preset))
                Effect()
            }
            is Release -> {
                val r = active(a.reserve)
                val amount = a.cents ?: r.cents
                require(amount in 0..r.cents && (amount > 0 || a.cents == null))
                reserve(a.reserve, r.copy(cents = r.cents - amount, released = amount == r.cents))
                Effect()
            }
            is Refill -> {
                val r = active(a.reserve)
                require(a.cents > 0)
                reserve(a.reserve, r.copy(cents = Math.addExact(r.cents, a.cents)))
                Effect()
            }
            is Purchase -> buy(a)
            is Loan -> lend(a)
            is Repay -> repay(a)
            is CloseDebt -> forgive(a)
            is Refund -> refund(a)
        }
        require(position.holdings >= 0)
        return Step(position, effect.copy(changes = delta))
    }

    private fun Account.legacyStateAtEntry() =
        if (legacySnapshot) interest?.until(bankDate(entry.at), balance) else interest

    private fun account(id: String, account: Account) {
        position = position.copy(accounts = position.accounts + (id to account))
    }

    // Include changes of ownership in the account statement at a zero bank delta.
    fun unchanged(id: String) { delta = delta + (id to 0L) }

    fun change(id: String, signed: Long) {
        require(id !in delta && signed != 0L)
        if (id == CASH) {
            require(position.cashDay == entry.day) { "Set a budget first or choose an account." }
            position = position.copy(cash = Math.addExact(position.cash, signed))
            checkFree()
        } else {
            val old = requireNotNull(position.accounts[id]) { "Choose an existing account." }
            require(!old.archived) { "Restore ${old.name} before using it." }
            val after = Math.addExact(old.balance, signed)
            val free = after - position.held(id)
            if (free < 0) throw AccountShortfall(id, -free, entry.id, entry.day, old.name)
            account(id, old.copy(balance = after, interest = old.legacyStateAtEntry()))
        }
        delta = delta + (id to signed)
    }

    private fun checkFree() {
        val free = position.available
        require(free >= 0) { "Daily cash is short by ${money(-free)} on ${entry.day}. Money set aside stays protected." }
    }

    private fun debit(sources: Map<String, Long>): Long {
        sources.forEach { (source, cents) ->
            require(cents > 0) { "Enter a positive amount for each source." }
            change(source, -cents)
        }
        return sources.values.total()
    }

    private fun reserve(id: String, value: Reserve) {
        require(position.cashDay == entry.day) { "Choose an active budget." }
        position = position.copy(reserves = position.reserves + (id to value))
        checkFree()
    }

    private fun active(id: String) = requireNotNull(position.reserves[id]?.takeUnless { it.released }) {
        "This reserve is no longer active."
    }

    private fun buy(a: Purchase): Effect {
        if (a.billCycle != null) payBill(a)
        require(a.categorySnapshot == null || (a.categorySnapshot.id == a.category && a.categorySnapshot.name.isNotBlank()))
        require(a.cents > 0) { "Enter an expense amount." }
        val people = a.borrowed + a.paidByOthers + a.advanced + a.treated
        require(people.all { it.person.isNotBlank() && it.cents > 0 && it.id.isNotBlank() })
        require(people.map { it.id }.distinct().size == people.size)
        val cash = a.sources[CASH] ?: 0
        if (a.reserve != null) {
            val r = active(a.reserve)
            require(r.preset == null || a.preset == r.preset) { "Use the matching preset." }
            require(a.reservedCents in 1..minOf(cash, r.cents)) { "Review the reserved amount." }
            if (a.preset != null) require(a.reservedCents == minOf(cash, r.cents))
            require(a.reservedCents == cash || a.supplementConfirmed) { "Confirm use of free cash." }
            reserve(a.reserve, r.copy(cents = r.cents - a.reservedCents))
        } else {
            require(a.reservedCents == 0L)
            require(a.preset == null || cash == 0L || position.reserves.values.none { it.preset == a.preset && it.cents > 0 }) {
                "Review matching money set aside."
            }
        }
        val tracked = a.held?.let { payHeld(a, it) } ?: debit(a.sources)
        if (a.groupShare != null) {
            require(a.plainPayment && a.noteCredit == 0L && a.groupShare >= 0)
            require(a.cents == if (tracked > 0) tracked else a.groupShare) { "Review your group payment." }
            return Effect(spending = a.personal)
        }
        require(a.noteCredit == 0L || a.noteCredit in 1..tracked && a.plainPayment) {
            "Only apply received contributions to an ordinary payment."
        }
        require((listOf(tracked, a.held?.cents ?: 0L) + (a.borrowed + a.paidByOthers).map { it.cents }).total() == a.cents) {
            "Payment sources must add up to the receipt."
        }
        require(a.advanced.map { it.cents }.total() <= tracked) { "Only money you paid can be advanced." }
        require(a.treated.map { it.cents }.total() <= a.personal) { "Treats cannot exceed your spending." }
        a.borrowed.forEach { debt(it.id, it.person, it.cents, Direction.IOwe) }
        a.advanced.forEach { debt(it.id, it.person, it.cents, Direction.OwedToMe) }
        return Effect(spending = a.personal, personalChanges = a.held?.let { a.sources.mapValues { -it.value } })
    }
}
