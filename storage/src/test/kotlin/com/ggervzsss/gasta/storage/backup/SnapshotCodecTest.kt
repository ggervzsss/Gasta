package com.ggervzsss.gasta.storage.backup

import com.ggervzsss.gasta.ledger.AccountType
import com.ggervzsss.gasta.ledger.CASH
import com.ggervzsss.gasta.ledger.NoteItem
import com.ggervzsss.gasta.ledger.Group
import com.ggervzsss.gasta.ledger.GroupBuy
import com.ggervzsss.gasta.ledger.Member
import com.ggervzsss.gasta.ledger.Catalog
import com.ggervzsss.gasta.ledger.Category
import com.ggervzsss.gasta.ledger.ChangeCatalog
import com.ggervzsss.gasta.ledger.Claim
import com.ggervzsss.gasta.ledger.Command
import com.ggervzsss.gasta.ledger.Cursor
import com.ggervzsss.gasta.ledger.Entry
import com.ggervzsss.gasta.ledger.FundEntry
import com.ggervzsss.gasta.ledger.FundKind
import com.ggervzsss.gasta.ledger.HeldShare
import com.ggervzsss.gasta.ledger.Hold
import com.ggervzsss.gasta.ledger.Institution
import com.ggervzsss.gasta.ledger.Journal
import com.ggervzsss.gasta.ledger.OpenAccount
import com.ggervzsss.gasta.ledger.OpenSheet
import com.ggervzsss.gasta.ledger.Preset
import com.ggervzsss.gasta.ledger.Purchase
import com.ggervzsss.gasta.ledger.PersonAmount
import com.ggervzsss.gasta.ledger.Record
import com.ggervzsss.gasta.ledger.Release
import com.ggervzsss.gasta.ledger.Start
import com.ggervzsss.gasta.ledger.StarterCatalog
import com.ggervzsss.gasta.ledger.budgetDay
import com.ggervzsss.gasta.ledger.calculate
import com.ggervzsss.gasta.ledger.held
import com.ggervzsss.gasta.ledger.institution
import com.ggervzsss.gasta.ledger.newId
import com.ggervzsss.gasta.ledger.report
import com.ggervzsss.gasta.storage.codec
import com.ggervzsss.gasta.storage.intentRow
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.util.zip.DeflaterOutputStream
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotCodecTest {
    private val first = Instant.parse("2026-12-31T20:05:00Z")
    private val next = Instant.parse("2027-01-01T20:00:00Z")
    private var source = Journal(newId())

    private fun append(
        vararg entries: Entry,
        replace: List<Entry> = emptyList(),
        at: Instant = first,
    ): Command {
        val command = Command(
            source.cursor.generation, source.cursor.revision, budgetDay(at).toString(),
            entries.toList(), replace, reason = if (replace.isEmpty()) "" else "Fare correction",
        )
        assertTrue(source.post(command, at))
        return command
    }

    private suspend fun encode(
        cursor: Cursor = source.cursor,
        records: List<Record> = source.history(),
    ) = SnapshotCodec.encode(cursor, next.toEpochMilli()) { after ->
        records.subList(after.toInt(), minOf(records.size, after.toInt() + 2)).map { it.intentRow() }
    }

    // Synthetic portable export from 0.23.1 with a fractional remainder and a split credit.
    @Test fun verifyOldInterestBeforeDroppingOnlyTheEstimate() = runBlocking {
        val file = requireNotNull(javaClass.getResourceAsStream("/interest-v4.gasta")).use { it.readBytes() }
        source = SnapshotCodec.stage(PortableBackup.open(file), next).journal
        val p = source.cursor.position
        val id = p.accounts.keys.single()
        val state = requireNotNull(p.accounts.getValue(id).interest)
        assertFalse(state.enabled)
        assertEquals(0L, state.fraction)
        assertEquals("2027-01-01", state.reconciled)
        assertEquals(1500107L, p.balance(id))
        assertEquals(1000070L, p.held(id))
        assertEquals(37L, source.active().last().effect.income)
        val restored = SnapshotCodec.stage(encode(), next).journal
        assertEquals(source.cursor, restored.cursor)
        assertEquals(source.history(), restored.history())
        assertEquals(source.active(), restored.active())
    }

    @Test fun heldFundsReplayWithUnchangedLegacySnapshot() = runBlocking {
        fun row(a: com.ggervzsss.gasta.ledger.Action) = Entry(a, first.toEpochMilli(), "UTC")
        val bank = row(OpenAccount("Bank", 500000))
        append(bank)
        val original = encode()
        assertFalse(codec.encodeToString(source.cursor).contains("funds"))
        val held = row(FundEntry(bank.id, FundKind.Deposit, 1000000, owner = "Parents"))
        append(held, row(Purchase(800000, emptyMap(), held = HeldShare(held.id, bank.id, 800000))))
        append(row(FundEntry(bank.id, FundKind.Keep, 200000, held.id)))
        val imported = SnapshotCodec.stage(PortableBackup.open(PortableBackup.portable(encode())), next).journal
        assertEquals(source.cursor, imported.cursor)
        assertEquals(source.active(), imported.active())
        val rollback = SnapshotCodec.stage(original, next).journal.cursor.position
        assertTrue(rollback.funds.isEmpty())
        assertEquals(500000, rollback.balance(bank.id))
    }

    private suspend fun reject(bytes: ByteArray, now: Instant = next) {
        try {
            SnapshotCodec.stage(bytes, now)
            throw AssertionError("Invalid snapshot was accepted.")
        } catch (_: IOException) {
            // No partial journal may escape.
        }
    }

    @Test fun reclassifyingDirectPaymentKeepsOriginalJournalAndBalances() = runBlocking {
        val payer = PersonAmount("Sam", 2500)
        val buy = Purchase(2500, emptyMap(), contributions = listOf(payer))
        val receipt = Entry(buy, first.toEpochMilli(), "UTC")
        append(receipt)
        val original = encode()
        val correction = buy.copy(contributions = emptyList(), treatsReceived = listOf(payer))
        append(replace = listOf(receipt.copy(action = correction)), at = next)
        val restored = SnapshotCodec.stage(PortableBackup.open(PortableBackup.portable(encode())), next).journal
        val rollback = SnapshotCodec.stage(original, next).journal
        assertEquals(source.history(), restored.history())
        assertEquals(rollback.history(), restored.history().dropLast(1))
        assertEquals(buy, rollback.find(receipt.id)!!.entry.action)
        assertEquals(correction, restored.find(receipt.id)!!.entry.action)
        assertEquals(rollback.cursor.position, restored.cursor.position)
        assertEquals(rollback.find(receipt.id)!!.effect, restored.find(receipt.id)!!.effect)
    }

    @Test fun backupKeepsImplicitCategoriesBeforeAndAfterTheFirstPurchase() = runBlocking {
        for (starter in StarterCatalog.entries) {
            source = Journal(newId(), starter)
            suspend fun checkRestore() {
                val payload = encode()
                val restored = SnapshotCodec.stage(payload, next).journal
                assertEquals(source.cursor, restored.cursor)
                assertEquals(source.active(), restored.active())
                val encoded = codec.encodeToString(source.cursor)
                assertEquals(starter != StarterCatalog.Original, encoded.contains("\"starter\""))
                assertEquals(source.cursor, codec.decodeFromString<Cursor>(encoded))
            }
            checkRestore()
            append(Entry(Start(500), first.toEpochMilli(), "UTC"))
            val buy = Entry(Purchase(100, category = "transport"), first.toEpochMilli(), "UTC")
            append(buy)
            append(replace = listOf(buy.copy(note = "Fare")))
            checkRestore()
            assertEquals(starter.categories, source.cursor.position.catalog.categories)
        }
    }

    @Test fun archiveRetainsOldEncodingPinsAndReceiptsAcrossPortableRestore() = runBlocking {
        val old = """{"id":"food","name":"Food","icon":"food"}"""
        val food = codec.decodeFromString<Category>(old)
        assertFalse(food.archived)
        assertEquals(old, codec.encodeToString(food))
        val catalog = Catalog(presets = listOf(Preset("meal", "Meal", 500, food.id)),
            pins = List(12) { if (it == 3) "meal" else null })
        fun entry(action: com.ggervzsss.gasta.ledger.Action) = Entry(action, first.toEpochMilli(), "UTC")
        append(entry(ChangeCatalog(catalog)), entry(Start(1000)))
        append(entry(Purchase(500, category = food.id, categorySnapshot = food)))
        val before = source.cursor.position
        val archived = catalog.setArchived(food.id, true)
        append(entry(ChangeCatalog(archived)))
        val file = PortableBackup.portable(encode())
        val restored = SnapshotCodec.stage(PortableBackup.open(file, null), next).journal
        assertEquals(source.active(), restored.active())
        assertEquals(source.cursor, restored.cursor)
        assertEquals(before.copy(catalog = archived), restored.cursor.position)
        assertTrue(restored.cursor.position.catalog.isArchived(food.id))
        assertEquals(catalog, restored.cursor.position.catalog.setArchived(food.id, false))
        assertTrue(runCatching { archived.copy(categories = archived.categories + Category("other", " FOOD ")).validate() }.isFailure)
    }

    @Test fun portableBackupKeepsTreatsAlongsideOlderReceipts() = runBlocking {
        val wallet = Entry(OpenAccount("Wallet", 20000), first.toEpochMilli(), "UTC")
        val buy = Purchase(4000, mapOf(wallet.id to 4000L))
        append(wallet, Entry(buy, first.toEpochMilli(), "UTC"))
        append(Entry(buy.copy(treated = listOf(PersonAmount("Sam", 2000))), first.toEpochMilli(), "UTC"))
        val file = PortableBackup.portable(encode())
        val restored = SnapshotCodec.stage(PortableBackup.open(file, null), next).journal
        assertEquals(source.active(), restored.active())
        assertEquals(source.cursor, restored.cursor)
    }

    @Test fun largePositionAndLargeCommandRoundTripWithoutASecondCopyOfNotes() = runBlocking {
        val note = OpenSheet("Synthetic", amount = 100, description = "ñ".repeat(512))
        fun entry() = Entry(note, first.toEpochMilli(), "UTC")
        repeat(1000) { append(entry()) }
        assertTrue(codec.encodeToString(source.cursor).toByteArray().size > 1024 * 1024)
        val file = PortableBackup.portable(encode())
        val restored = SnapshotCodec.stage(PortableBackup.open(file, null), next).journal
        assertEquals(source.cursor, restored.cursor)
        assertEquals(source.history(), restored.history())
        append(*Array(1000) { entry() })
        assertTrue(codec.encodeToString(source.history().last()).toByteArray().size > 1024 * 1024)
        assertEquals(source.cursor, SnapshotCodec.stage(encode(), next).journal.cursor)
    }

    @Test fun capacityFailureIsDistinctFromCorruption() = runBlocking {
        val large = OpenSheet("Test", amount = 100, description = "₱".repeat(1_500_000))
        append(Entry(large, first.toEpochMilli(), "UTC"))
        assertTrue(runCatching { source.history().single().intentRow() }.exceptionOrNull() is IllegalArgumentException)
        val oversized = source.cursor.copy(revision = 100_001)
        val failure = runCatching { encode(oversized) }.exceptionOrNull() as BackupFileException
        assertEquals(BackupFileException.Reason.Capacity, failure.reason)
    }

    @Test fun restoredCustomBankKeepsItsIssuerAndFormerlyUnreservedNickname() = runBlocking {
        val bank = Entry(OpenAccount("SecurityBank · PNB", 12345, AccountType.Bank, "SecurityBank"),
            first.toEpochMilli(), "Asia/Manila")
        append(bank)
        val restored = SnapshotCodec.stage(encode(), next).journal
        assertEquals(source.history(), restored.history())
        assertEquals(source.cursor, restored.cursor)
        val account = restored.cursor.position.accounts.getValue(bank.id)
        assertEquals("SecurityBank · PNB", account.name)
        assertEquals(Institution.SecurityBank, account.institution)
        assertEquals(12345L, account.balance)
    }

    @Test fun firstFlowReplaysCorrectedFareAndCarryOnce() = runBlocking {
        val at = first.toEpochMilli()
        val zone = "Asia/Manila"
        val wallet = Entry(OpenAccount("Wallet", 100_000), at, zone)
        val reserve = Entry(Hold("Lunch", 10_000), at, zone)
        val fare = Entry(Purchase(calculate("50+35").cents), at, zone)
        append(wallet)
        append(Entry(Start(sources = mapOf(wallet.id to 50_000L)), at, zone))
        append(reserve)
        assertEquals(40_000L, source.cursor.position.available)
        val charge = append(fare)
        assertFalse(source.post(charge, first))
        assertEquals(31_500L, source.cursor.position.available)
        append(replace = listOf(fare.copy(action = Purchase(8_000))))
        assertEquals(32_000L, source.cursor.position.available)
        append(Entry(Release(reserve.id), at, zone))
        assertEquals(42_000L, source.cursor.position.available)
        append(
            Entry(Start(), next.toEpochMilli(), zone),
            Entry(Claim("2027-01-01", CASH, 42_000), next.toEpochMilli(), zone),
            at = next,
        )

        val restored = SnapshotCodec.stage(encode(), next).journal
        assertEquals(source.cursor, restored.cursor)
        assertEquals(source.active(), restored.active())
        assertEquals(source.history(), restored.history())
        assertEquals(92_000L, restored.cursor.position.holdings)
        assertEquals(42_000L, restored.cursor.position.available)
        assertTrue(restored.cursor.position.pending.isEmpty())
        assertFalse(restored.post(charge, first))
        assertEquals(1, restored.active().count { it.entry.action is Claim })
        assertEquals(1, restored.active().count { it.entry.action is Purchase })
        val report = restored.active().report(LocalDate.parse("2027-01-01"), LocalDate.parse("2027-12-31"))
        assertEquals(8_000L, report.spending)
    }

    @Test fun replayRejectsInvalidBalancesDatesAndIdentities() = runBlocking {
        val opening = Entry(Start(1_000), first.toEpochMilli(), "UTC")
        val purchase = Entry(Purchase(500), first.toEpochMilli(), "UTC")
        val a = append(opening)
        val b = append(purchase)
        val rows = source.history()
        suspend fun rejectChange(command: Command) {
            reject(encode(records = listOf(rows.first(), rows.last().copy(command = command))))
        }
        rejectChange(b.copy(id = a.id))
        rejectChange(b.copy(generation = newId()))
        rejectChange(b.copy(add = listOf(purchase.copy(id = opening.id))))
        rejectChange(b.copy(add = listOf(purchase.copy(action = Purchase(1_001)))))
        rejectChange(b.copy(add = listOf(purchase.copy(day = "2026-12-31"))))
        rejectChange(b.copy(add = listOf(purchase.copy(at = next.toEpochMilli()))))
        reject(encode(source.cursor.copy(position = source.cursor.position.copy(cash = 501))))
        reject(encode(), first)
    }

    @Test fun framingRejectsMissingIdsUnknownVersionsAndLengthAbuse() = runBlocking {
        source = Journal(newId(), StarterCatalog.Original)
        fun build(version: Int = 1, frame: String? = null, length: Int = Int.MAX_VALUE): ByteArray {
            val compressed = ByteArrayOutputStream()
            DataOutputStream(DeflaterOutputStream(compressed)).use { out ->
                out.writeInt(version)
                out.writeLong(next.toEpochMilli())
                val cursor = codec.encodeToString(source.cursor).toByteArray()
                out.writeInt(cursor.size)
                out.write(cursor)
                val bytes = frame?.toByteArray()
                out.writeInt(bytes?.size ?: length)
                if (bytes != null) out.write(bytes)
            }
            return compressed.toByteArray()
        }

        assertEquals(source.cursor, SnapshotCodec.stage(encode(), next).journal.cursor)
        val opening = append(Entry(Start(1_000), first.toEpochMilli(), "UTC"))
        val json = codec.encodeToString(source.history().single())
        val stripped = json.replace(",\"id\":\"${opening.id}\"", "")
        assertTrue(stripped != json)
        reject(build(frame = stripped))
        reject(build(frame = json.replace("\"fresh\":1000", "\"fresh\":123,\"fresh\":1000")))
        assertEquals(source.cursor, SnapshotCodec.stage(build(frame = json), next).journal.cursor)
        reject(build(version = 6, frame = json))
        reject(build(length = Int.MAX_VALUE))
        reject(build(length = -1))
        val valid = encode()
        reject(valid.copyOf(valid.size - 1))
        reject(valid + 0)
        reject(valid + valid)
    }

    @Test fun restoreSharedReceiptsAndTheirEdgesExactlyOnce() = runBlocking {
        fun entry(a: com.ggervzsss.gasta.ledger.Action) = Entry(a, first.toEpochMilli(), "UTC")
        val note = entry(OpenSheet("Travel", amount = 5000))
        val group = entry(Group("Trip", listOf(Member("You", true, "a"), Member("B", id = "b"))))
        val expense = entry(Purchase(500))
        val payment = entry(Purchase(700, groupShare = 500))
        append(entry(Start(5000)), note, expense, entry(NoteItem(note.id, 500, receipt = expense.id,
            occurredAt = expense.at)), group, payment, entry(GroupBuy(group.id, "a", 1000,
            mapOf("a" to 500L, "b" to 500L), payments = mapOf("a" to 700L, "b" to 300L), receipt = payment.id)))
        val restored = SnapshotCodec.stage(encode(), next).journal
        assertEquals(source.active(), restored.active())
        assertEquals(source.cursor, restored.cursor)
        assertEquals(1, restored.dependents(expense.id).size)
        assertEquals(1, restored.dependents(payment.id).size)
        assertEquals(3800L, restored.cursor.position.cash)
        assertEquals(1000L, restored.active().sumOf { it.effect.spending })
    }

    @Test fun v2AndV3RestoreNotesAndSinglePayerGroupsWithoutChargingThem() = runBlocking {
        for ((version, starter) in listOf(2 to StarterCatalog.Original, 3 to StarterCatalog.Everyday)) {
            source = Journal(newId(), starter)
            fun entry(a: com.ggervzsss.gasta.ledger.Action) = Entry(a, first.toEpochMilli(), "UTC")
            val group = entry(Group("Weekend", listOf(Member("You", true, "me"), Member("Sam", id = "sam"))))
            append(entry(Start(50000)), entry(OpenSheet("Trip", amount = 90000)), group,
                entry(GroupBuy(group.id, "me", 30000)), entry(Purchase(1000)))

            // Older headers carry a cursor digest but no starter frame.
            val bytes = ByteArrayOutputStream()
            DataOutputStream(DeflaterOutputStream(bytes)).use { out ->
                fun frame(text: String) {
                    val data = text.encodeToByteArray()
                    out.writeInt(data.size)
                    out.write(data)
                }
                out.writeInt(version)
                out.writeLong(next.toEpochMilli())
                out.writeLong(source.cursor.revision)
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                out.write(digest.digest(codec.encodeToString(source.cursor).encodeToByteArray()))
                frame(codec.encodeToString(source.cursor.generation))
                source.history().forEach { record ->
                    val text = codec.encodeToString(record)
                    for (field in listOf("groupShare", "noteCredit", "payments", "linked"))
                        assertFalse(text.contains("\"" + field + "\":"))
                    frame(text)
                }
            }
            val restored = SnapshotCodec.stage(bytes.toByteArray(), next).journal
            assertEquals(source.cursor, restored.cursor)
            assertEquals(49000L, restored.cursor.position.cash)
            assertEquals(1000L, restored.active().sumOf { it.effect.spending })
            assertEquals(15000L, restored.cursor.position.groups.getValue(group.id).balances()["me"])
        }
    }
}
