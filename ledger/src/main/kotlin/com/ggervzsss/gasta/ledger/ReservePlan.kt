package com.ggervzsss.gasta.ledger

/** A deleted preset leaves the original reserve spendable with its original
 * identity. It must never silently bind to another preset with the same name. */
data class SetAsideItem(val id: String, val reserve: Reserve, val preset: Preset?) {
    val name get() = preset?.name ?: reserve.purpose
    val uses get() = preset?.let { reserve.cents / it.cents }
    val extra get() = preset?.let { reserve.cents % it.cents }
}

fun Position.setAsideItems(): List<SetAsideItem> {
    val byId = catalog.presets.associateBy { it.id }
    return reserves.mapNotNull { (id, r) ->
        if (r.released) null else SetAsideItem(id, r, byId[r.preset])
    }
}

fun Position.reserveQuote(id: String, cents: Long): PresetQuote {
    val r = requireNotNull(reserves[id]?.takeIf { !it.released && it.cents > 0 }) {
        "Review the money still set aside."
    }
    val category = catalog.presets.find { it.id == r.preset }?.category
    return quoteCash(id, r.preset, cents, category)
}

internal fun Position.quoteCash(id: String?, preset: String?, cents: Long, category: String?): PresetQuote {
    require(cents > 0) { "Enter an expense amount." }
    val covered = minOf(cents, reserves[id]?.cents ?: 0L)
    val purchase = Purchase(cents, category = category, preset = preset, reserve = id, reservedCents = covered)
    return PresetQuote(purchase, Math.subtractExact(available, cents - covered), covered in 1 until cents)
}

data class ReservePlan(val action: Action, val remaining: Long, val availableAfter: Long)

fun Position.planReserve(action: Action): ReservePlan {
    require(cashDay != null) { "Start a daily budget first." }
    fun balance(id: String) = requireNotNull(reserves[id]?.takeUnless { it.released }) {
        "This reserve is no longer active."
    }.cents
    fun add(amount: Long, current: Long): ReservePlan {
        require(amount > 0) { "Enter a positive amount." }
        require(amount <= available) { "Short by ${money(amount - available)}." }
        return ReservePlan(action, Math.addExact(current, amount), available - amount)
    }
    return when (action) {
        is Hold -> {
            require(action.purpose.isNotBlank()) { "Enter a purpose." }
            if (action.preset != null) {
                require(catalog.presets.any { it.id == action.preset }) { "Choose an existing preset." }
                require(reserves.values.none { !it.released && it.preset == action.preset }) {
                    "Top up the existing reserve for this preset."
                }
            }
            add(action.cents, 0L)
        }
        is Refill -> add(action.cents, balance(action.reserve))
        is Release -> {
            val current = balance(action.reserve)
            val release = action.cents ?: current
            require(release in 0..current && (release > 0 || action.cents == null)) {
                "Release up to ${money(current)}."
            }
            ReservePlan(action, current - release, Math.addExact(available, release))
        }
        else -> throw IllegalArgumentException("Choose a reserve action.")
    }
}

/** Price a replacement against the reserve immediately before its original
 * purchase. Replay still checks any later purchases, top-ups and releases. */
fun Purchase.reviseReserve(replacement: Purchase, reservedBefore: Long): Purchase {
    val cash = replacement.sources[CASH] ?: 0L
    val covered = if (reserve == null) 0L else minOf(cash, reservedBefore)
    return replacement.copy(
        preset = preset,
        billCycle = billCycle,
        reserve = reserve.takeIf { covered > 0L },
        reservedCents = covered,
        supplementConfirmed = covered in 1 until cash,
    )
}

val Purchase.reserveSupplement: Long
    get() = if (reserve == null) 0L else sources.getValue(CASH) - reservedCents
