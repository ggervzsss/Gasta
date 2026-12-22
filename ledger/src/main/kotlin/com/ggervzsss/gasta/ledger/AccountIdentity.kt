package com.ggervzsss.gasta.ledger

/** The institution is stored independently of the nickname. Art and UI
 * colors remain a presentation decision and never enter the journal. */
enum class Institution(val title: String, val kind: AccountType) {
    MariBank("MariBank", AccountType.Bank),
    GoTyme("GoTyme", AccountType.Bank),
    LandBank("LANDBANK", AccountType.Bank),
    GCash("GCash", AccountType.Wallet),
    Maya("Maya", AccountType.Wallet),
    Cash("Cash wallet", AccountType.Cash);

    companion object {
        private fun normalize(name: String) = name.filter(Char::isLetterOrDigit).lowercase()
        private val names = entries.associateBy { normalize(it.title) }
        fun find(name: String) = names[normalize(name)]
    }
}

val Account.institution: Institution?
    get() = if (kind == AccountType.Cash) Institution.Cash
        else Institution.find(issuer ?: name.substringBefore(" · "))

val Account.nickname: String
    get() = when {
        issuer == null -> name
        name == issuer -> ""
        else -> name.removePrefix("$issuer · ")
    }

fun accountName(kind: AccountType, issuer: String, nickname: String): String {
    require(issuer.isNotBlank() && issuer == issuer.trim()) { "Enter an institution." }
    val institution = Institution.find(issuer)
    require(institution == null || institution.kind == kind && issuer == institution.title) {
        "Choose ${institution?.title} from the institution list."
    }
    require(kind != AccountType.Cash || institution == Institution.Cash) { "Choose a cash wallet." }
    val alias = nickname.trim()
    val aliasProvider = Institution.find(alias)
    require(aliasProvider == null || aliasProvider == institution) { "Use a nickname such as Savings or Payroll." }
    return when {
        alias.isBlank() || alias.equals(issuer, true) -> issuer
        kind == AccountType.Cash -> alias
        else -> "$issuer · $alias"
    }
}

fun Position.requireDistinctAccount(name: String, except: String? = null) {
    require(accounts.none { (id, account) -> id != except && account.name.equals(name, true) }) {
        "Use a different nickname to distinguish this account."
    }
}

fun Account.removalBlocker(hasActivity: Boolean): String? = when {
    balance != 0L -> "Move the remaining ${money(balance)} before closing this account. Archive it to keep its statement."
    hasActivity -> "This account has recorded activity. Archive it to keep its statement and receipts."
    interest != null -> "Interest settings refer to this account. Archive it to keep its history."
    else -> null
}

internal fun Account.validateIdentity() {
    if (issuer != null) require(name == accountName(kind, issuer, nickname)) {
        "Keep the original institution when changing a nickname."
    }
}

data class StatementLine(val posted: Posted, val delta: Long, val balanceAfter: Long)

/** Input is newest first. Always compute balances before filtering by direction. */
fun statementLines(account: String, balance: Long, rows: List<Posted>): List<StatementLine> {
    var next = balance
    return rows.map { row ->
        val change = row.effect.changes[account] ?: 0L
        val line = StatementLine(row, change, next)
        next = Math.subtractExact(next, change)
        line
    }
}
