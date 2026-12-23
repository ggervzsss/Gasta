package com.ggervzsss.gasta.app

import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.ggervzsss.gasta.ledger.*
import com.ggervzsss.gasta.storage.RoomLedger
import com.ggervzsss.gasta.storage.backup.LedgerBackups
import com.ggervzsss.gasta.storage.backup.PortableBackup
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** Generate disposable data through the shipping ledger and import each file over a different ledger.
 * Pass -e samples true on an isolated device to retain the encrypted examples in the fixture cache. */
class SampleBackupTest {
    @Test fun exportAndRestoreAllStates() {
        requireFixtureDevice()
        // Keep the test foregrounded on phones which suspend background instrumentation.
        ActivityScenario.launch(ComponentActivity::class.java).use {
            runBlocking { verifyFiles() }
        }
    }

    private suspend fun verifyFiles() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val retain = InstrumentationRegistry.getArguments().getString("samples") == "true"
        val zone = ZoneId.of("Asia/Manila")
        val now = Clock.system(zone).instant()
        val clock = Clock.fixed(now, zone)
        val day = budgetDay(now)
        val folder = File(context.cacheDir, "samples-" + newId()).apply { check(mkdir()) }
        val key = newId().replace("-", "").take(18).toCharArray()
        val source = "demo-" + newId() + ".db"
        val target = "check-" + newId() + ".db"
        try {
            RoomLedger.open(context, clock, source).use { store ->
                RoomLedger.open(context, clock, target).use { checkStore ->
                    checkStore.home()
                    val exporter = LedgerBackups(store, clock)
                    val importer = LedgerBackups(checkStore, clock)
                    suspend fun sample(label: String) {
                        val expected = store.home()
                        val file = File(folder, "Gasta-$label-$day.gasta")
                        file.writeBytes(exporter.export(key))
                        val bytes = file.inputStream().use { PortableBackup.read(it) }
                        val review = importer.preview(bytes, key)
                        check(review.position == expected.position)
                        importer.restore(review, bytes, key) { rollback ->
                            val copy = File(folder, "rollback")
                            copy.writeBytes(rollback)
                            copy.readBytes().also { check(copy.delete()) }
                        }
                        val restored = checkStore.home()
                        check(restored.position == expected.position)
                        val year = Period(day.minusYears(1).toString(), day.toString())
                        check(checkStore.report(year) == store.report(year))
                        File(folder, "counts.txt").appendText("$label  ${review.entryCount} entries  " +
                            "${review.recordCount} revisions  ${money(restored.position.available)} available  " +
                            "${money(restored.position.pending.values.total())} pending\n")
                    }
                    store.home()
                    sample("Empty")
                    val data = SampleLedger(day, zone, clock.millis())
                    store.save(store.home().command(add = data.history()))
                    sample("Rollover")
                    store.save(store.home().command(add = data.currentDay()))
                    val original = data.coffee
                    store.save(store.home().command(replace = listOf(original.copy(note = "Iced coffee")),
                        reason = "Corrected the drink description"))
                    sample("Explore")
                    importer.restoreEmpty(folder, day, key)
                    check(checkStore.home().cursor.revision == 0L)
                }
            }
            if (retain) {
                File(folder, "passphrase.txt").writeText(String(key))
                check(folder.renameTo(File(context.cacheDir, "verified-samples")))
            }
        } finally {
            key.fill('0')
            context.deleteDatabase(source)
            context.deleteDatabase(target)
            folder.deleteRecursively()
        }
    }

    private suspend fun LedgerBackups.restoreEmpty(folder: File, day: LocalDate, key: CharArray) {
        val bytes = File(folder, "Gasta-Empty-$day.gasta").readBytes()
        restore(preview(bytes, key), bytes, key) { rollback ->
            val file = File(folder, "reset-copy")
            file.writeBytes(rollback)
            file.readBytes().also { check(file.delete()) }
        }
    }
}

internal class SampleLedger(val today: LocalDate, val zone: ZoneId, val now: Long) {
    private val rows = mutableListOf<Entry>()
    private val accounts = mutableMapOf<Institution, String>()
    private val bank get() = accounts.getValue(Institution.MariBank)
    private val mobile get() = accounts.getValue(Institution.GCash)
    private val savings get() = accounts.getValue(Institution.GoTyme)
    lateinit var coffee: Entry

    private fun date(offset: Long) = today.plusDays(offset).toString()
    private fun add(daysAgo: Long, hour: Int, action: Action, note: String = "", minute: Int = 0): String {
        val at = today.minusDays(daysAgo).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
        val row = Entry(action, minOf(at, now), zone.id, note = note)
        rows.add(row)
        return row.id
    }

    fun history(): List<Entry> {
        val presets = listOf(
            Preset("ride", "Transport", 1500, "transport", "Jeepney to work", "transport"),
            Preset("latte", "Coffee", 4500, "coffee", "Iced coffee", "coffee"),
            Preset("lunch", "Lunch", 12000, "food", "Rice bowl", "food"),
            Preset("water", "Water", 2000, "food", "Water refill", "water"),
            Preset("snack", "Snack", 3000, "food", "Banana cue", "snack"),
            Preset("market", "Groceries", 25000, "groceries", "Market basket", "shopping"),
            Preset("taxi", "Taxi", 15000, "transport", "Ride home", "taxi"),
            Preset("milk", "Milk tea", 7500, "food", "Wintermelon", "drink"),
            Preset("bike", "Bike rental", 5000, "transport", "Park ride", "bike"),
            Preset("mobile", "Prepaid data", 9900, "bills", "Weekly load", "phone"),
            Preset("art", "Sketch paper", 8250, "craft", "Supplies", "education"),
        )
        val catalog = Catalog(Catalog().categories + Category("craft", "Arts and crafts", "education"),
            presets, List(12) { presets.take(9).getOrNull(it)?.id })
        add(361, 7, ChangeCatalog(catalog))
        val balances = listOf(1250042L, 524000L, 875000L, 284000L, 132525L, 420000L, 235500L,
            154025L, 680000L, 92000L, 85000L, 0L, 125000L)
        Institution.entries.forEachIndexed { i, issuer ->
            accounts[issuer] = add(361, 8, OpenAccount(issuer.title, balances[i], issuer.kind, issuer.title))
        }
        val old = add(360, 9, OpenAccount("Travel cash", 0, AccountType.Cash))
        add(360, 10, UpdateAccount(old, "Travel cash", true))
        add(359, 10, SetInterest(bank, RateTiers(250, 5000000, 125, 2000), true))
        for (i in 11 downTo 0) {
            val ago = i * 30L + 27
            add(ago, 8, External(bank, 130000, FlowKind.Deposit), "Freelance payment")
            add(ago, 12, Purchase(52000L + i * 1755, mapOf(bank to 52000L + i * 1755), category = "groceries"), "Sunday market")
            add(ago - 3, 14, Purchase(9900, mapOf(mobile to 9900), category = "bills"), "Mobile data")
            add(ago - 6, 11, Purchase(8000L + i * 250, mapOf(bank to 8000L + i * 250), category = "craft"), "Watercolour paper")
        }
        for (d in 20L downTo 2L) {
            if (d == 11L) continue
            add(d, 7, Start(if (d == 12L) 0 else 35000))
            if (d == 12L) continue
            add(d, 8, Purchase(1500, category = "transport", preset = "ride"), "Morning jeepney", 15)
            add(d, 12, Purchase(8500 + d * 150, category = "food"), "Lunch at the canteen", 20)
            if (d % 2L == 0L) add(d, 15, Purchase(4500, category = "coffee"), "Cold brew")
            val rest = 35000L - 1500 - (8500 + d * 150) - if (d % 2L == 0L) 4500 else 0
            add(d, 19, Move(mapOf(CASH to rest), savings), "Evening savings")
        }
        add(16, 10, External(mobile, 150000, FlowKind.Deposit), "Cash in")
        add(14, 15, External(bank, 50000, FlowKind.Withdrawal), "ATM withdrawal")
        add(9, 10, InterestCredit(bank, date(-10), 1480), "Monthly interest")
        val shoes = add(8, 13, Purchase(89550, mapOf(bank to 89550), category = "shopping"), "Running shoes")
        add(5, 11, Refund(shoes, bank, 9550, 9550), "Price adjustment")
        add(4, 14, Purchase(54000, mapOf(bank to 30000, mobile to 14000),
            contributions = listOf(PersonAmount("Sol", 10000)), advanced = listOf(PersonAmount("Pia", 18000)),
            category = "food"), "Lunch with friends")
        add(4, 16, Purchase(6500, emptyMap(), listOf(PersonAmount("Leo", 6500)), category = "transport"), "Bus ticket")
        loansAndBills()
        groupsAndNotes()
        add(1, 7, Start(50000))
        add(1, 9, Purchase(8500, category = "transport"), "Morning ride")
        add(1, 12, Purchase(12500, category = "food"), "Grilled chicken")
        add(1, 17, Purchase(12500, category = "groceries"), "Fruit stand")
        return rows.sortedBy { it.at }
    }

    private fun loansAndBills() {
        val loan = add(17, 9, Loan("Sora", 300000, Direction.IOwe, bank), "Laptop repair")
        add(17, 10, LoanDates(loan, Installments(date(-1), 3, 300000, weekly = true)))
        add(2, 10, Repay(loan, 50000, 1250, bank), "First partial payment")
        val lent = add(12, 10, Loan("Tala", 200000, Direction.OwedToMe, mobile), "Tuition")
        add(12, 11, LoanDates(lent, Installments(date(2), 2, 200000)))
        val settled = add(16, 12, Loan("Ari", 35000, Direction.IOwe), "Concert ticket")
        add(7, 12, Repay(settled, 35000, account = bank))
        add(6, 9, Loan("Nico", 60000, Direction.IOwe), "Ferry tickets")
        add(4, 10, Loan("Nico", 25000, Direction.IOwe), "Snacks")
        add(14, 7, ChangeBill("Water", date(2), monthly = true))
        add(14, 7, ChangeBill("Electricity", date(0), 148550, monthly = true))
        add(14, 7, ChangeBill("Gym membership", date(-2), 89900, monthly = true))
        add(14, 7, ChangeBill("Workshop fee", date(4), 35000, category = "education"))
        val internet = add(14, 7, ChangeBill("Home internet", date(-1), 149900, monthly = true))
        add(2, 13, Purchase(149900, mapOf(bank to 149900), category = "bills",
            billCycle = "$internet:${date(-1)}"), "Home internet")
        add(9, 7, ChangeBill("Old cable plan", date(7), 55000, monthly = true, archived = true))
    }

    private fun groupsAndNotes() {
        val me = Member("You", true)
        val lia = Member("Lia")
        val teo = Member("Teo")
        val people = listOf(me, lia, teo)
        val trip = add(10, 9, Group("Baguio weekend", people, icon = GroupIcon.Trip))
        add(10, 10, GroupBuy(trip, me.id, 360000, people.associate { it.id to 120000L }, label = "Cabin rental"))
        add(9, 11, GroupBuy(trip, lia.id, 45000, mapOf(me.id to 20000L, lia.id to 25000L), true, "Taxi to the terminal"))
        add(6, 10, Settlement(trip, teo.id, me.id, 50000))
        val flat = add(8, 10, Group("Apartment", people, icon = GroupIcon.Home))
        add(8, 12, GroupBuy(flat, teo.id, 126000, people.associate { it.id to 42000L }, label = "Cleaning supplies"))
        val party = add(6, 8, Group("Birthday picnic", listOf(me, lia), icon = GroupIcon.Celebration))
        add(6, 9, GroupBuy(party, me.id, 80000, mapOf(me.id to 40000L, lia.id to 40000L), label = "Cake"))
        add(6, 10, Settlement(party, lia.id, me.id, 40000))
        add(5, 10, Group("Office lunches", people, archived = true, icon = GroupIcon.Food))
        add(3, 9, OpenSheet("Team gift", listOf(Portion("You", "Cash", 60000, true),
            Portion("Lia", "GCash", 70000), Portion("Teo", "Maya", 50000)), date(2), "Gifts",
            description = "Notebook, pen and wrapping paper", pinned = true))
        add(2, 10, OpenSheet("Cabin quote", date = date(18), category = "Travel", amount = 480000,
            description = "Two nights for three people, breakfast included.", pinned = true))
        add(2, 13, OpenSheet("Camera repair", amount = 125000, category = "Repairs"))
        add(1, 9, OpenSheet("Reading chair", amount = 320000, category = "Home", archived = true))
    }

    fun currentDay(): List<Entry> {
        rows.clear()
        add(0, 6, Start(50000))
        add(0, 6, Claim(date(-1), savings, 10000))
        add(0, 6, Claim(date(-1), CASH, 6500))
        add(0, 7, External(CASH, 5000, FlowKind.Increase), "Extra allowance")
        add(0, 7, Hold("Commute", 1000, "ride"), minute = 10)
        add(0, 7, Hold("Coffee", 4500, "latte"), minute = 12)
        add(0, 7, Hold("Mobile load", 3000), minute = 14)
        add(0, 8, External(CASH, 4000, FlowKind.Decrease), "Cash returned", 42)
        add(0, 9, Move(mapOf(bank to 5000, mobile to 2500), savings), "Weekend savings")
        add(0, 10, Purchase(4500, category = "coffee"), "Coffee", 15)
        coffee = rows.last()
        add(0, 12, Purchase(12000, category = "food"), "Lunch", 27)
        add(0, 13, Purchase(8500, category = "transport"), "Transport", 51)
        return rows.toList()
    }
}
