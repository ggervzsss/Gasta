package com.ggervzsss.gasta.ledger

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class AccountIdentityTest {
    @Test fun olderAccountsAndOpeningEntriesRoundTripWithoutNewFields() {
        val old = """{"name":"GCash","kind":"Wallet","balance":100,"archived":false}"""
        val json = Json { encodeDefaults = true }
        val account = json.decodeFromString<Account>(old)
        assertEquals(Institution.GCash, account.institution)
        assertEquals(old, json.encodeToString(account))
        val opening = """{"name":"Checking","cents":0,"kind":"Bank"}"""
        assertEquals(opening, json.encodeToString(json.decodeFromString<OpenAccount>(opening)))
        assertNull(Account("Unknown", AccountType.Bank, 0).institution)
    }

    @Test fun providerSurvivesRenameArchiveAndReplay() {
        val now = Instant.parse("2027-01-01T12:00:00Z")
        val journal = Journal("demo")
        fun post(action: Action): String {
            val entry = Entry(action, now.toEpochMilli(), "Asia/Manila")
            val home = Dashboard(journal.cursor, entry.day, emptyList())
            journal.post(home.command(add = listOf(entry)), now)
            return entry.id
        }
        val id = post(OpenAccount("MariBank · Trips", 9000, AccountType.Bank, "MariBank"))
        post(UpdateAccount(id, "MariBank · Travel", true))
        assertThrows(IllegalArgumentException::class.java) { post(UpdateAccount(id, "GoTyme", false)) }
        post(UpdateAccount(id, "MariBank · Travel", false))
        val copy = Journal("demo")
        journal.history().forEach { copy.post(it.command, Instant.ofEpochMilli(it.committedAt)) }
        val account = copy.cursor.position.accounts.getValue(id)
        assertEquals("Travel", account.nickname)
        assertEquals(Institution.MariBank, account.institution)
        assertEquals(9000, account.balance)
        assertEquals(journal.cursor, copy.cursor)
        assertThrows(IllegalArgumentException::class.java) {
            copy.cursor.position.requireDistinctAccount("MARIBANK · TRAVEL")
        }
    }

    @Test fun allowGenericInstitutionsButRejectMisleadingIdentities() {
        assertEquals("Payroll", accountName(AccountType.Cash, "Cash wallet", "Payroll"))
        assertEquals("Credit Union · Travel", accountName(AccountType.Bank, "Credit Union", "Travel"))
        assertThrows(IllegalArgumentException::class.java) { accountName(AccountType.Bank, "GCash", "") }
        assertThrows(IllegalArgumentException::class.java) { accountName(AccountType.Bank, "GoTyme", "MariBank") }
        assertThrows(IllegalArgumentException::class.java) { accountName(AccountType.Wallet, "G-Cash", "") }
        val empty = Account("Empty", AccountType.Bank, 0)
        assertNull(empty.removalBlocker(false))
        assertNotNull(empty.removalBlocker(true))
        assertNotNull(empty.copy(balance = 1).removalBlocker(false))
    }
}
