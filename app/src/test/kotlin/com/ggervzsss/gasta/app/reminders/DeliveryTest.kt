package com.ggervzsss.gasta.app.reminders

import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.LocalDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class DeliveryTest {
    private val due = LocalDate.of(2028,2,29)
    private val date = due.toString()
    private val zone = ZoneId.of("Asia/Manila")
    private val morning = due.atTime(9,0)
    private val clock = morning.atZone(zone).toInstant()
    private val bill = Bill("id","Price",date,10,false,null,"",false,29)
    private val today = Dashboard(Cursor("install",position = Position(bills = mapOf("id" to bill))),date,emptyList())
    private val prefs = Alerts(enabled = true, bills = true)

    @Test fun v20QuietHoursDuplicateDeliveryRebootPaidAndRestore() = runBlocking {
        suspend fun alert(
            home: Dashboard = today, settings: Alerts = prefs, time: LocalDateTime = morning,
            delivered: Set<String> = emptySet(),
        ) = planNotice(settings,home,time.atZone(zone).toInstant(),time,delivered,null,null) { error("Unexpected report") }
        assertNull(alert(settings = prefs.copy(enabled = false)))
        assertNull(alert(time = due.atTime(22,0)))
        assertNull(alert(time = due.atTime(6,59)))
        assertNull(alert(time = morning.minusNanos(1)))
        val initial = requireNotNull(alert())
        assertEquals("Bills",initial.target)
        assertFalse(initial.title.contains(bill.name))
        val persisted = setOf("install:$date:${initial.id}")
        assertNull(alert(delivered = persisted))
        assertNull(alert(time = morning.plusHours(1),delivered = persisted))
        val closed = bill.copy(paid = listOf(PaidCycle(bill.cycle,date,date,"receipt",bill.name,10)))
        assertNull(alert(home = today.copy(cursor = Cursor("install",position = Position(bills = mapOf("id" to closed))))))
        assertNull(alert(home = today.copy(cursor = Cursor("new"))))
        assertEquals(initial,alert(home = today.copy(cursor = today.cursor.copy(generation = "restored")),delivered = persisted))
    }

    @Test fun v20IdleCooldownCrossesClockChangesAndInsightReadsBudgetWeek() = runBlocking {
        val idle = Alerts(enabled = true,idle = true,insight = true)
        val now = clock.toEpochMilli()
        val hour = 3600000L
        suspend fun choose(last: Long?, foreground: Long) =
            planNotice(idle,today,clock,morning,emptySet(),last,foreground) {
                assertEquals(due,it)
                spendingSummary(23400L, null)
            }
        assertNull(choose(now - hour,now - hour))
        assertEquals("Home",choose(now - 6*hour,now - hour)?.target)
        assertEquals("Reports",choose(null,now)?.target)
        assertEquals("Reports",choose(now + hour,now + hour)?.target)
    }

    @Test fun weeklyChangesKeepThePrivateTitleAndOriginalDeliveryKey() = runBlocking {
        val settings = Alerts(enabled = true, insight = true, details = true)
        val delivered = mutableSetOf<String>()
        suspend fun alert() = planNotice(settings, today, clock, morning, delivered, null, null) {
            spendingSummary(24000L, WeeklyChange(23000, 16000, 4))
        }
        val result = requireNotNull(alert())
        assertEquals("Your spending summary is ready", result.title)
        assertEquals("Last seven complete days · ₱70.00 more than usual", result.message)
        assertEquals("Last seven budget days · ₱240.00", spendingSummary(24000, null))
        assertNull(spendingSummary(0, null))
        delivered.add("install:$date:insight")
        assertNull(alert())
    }
}
