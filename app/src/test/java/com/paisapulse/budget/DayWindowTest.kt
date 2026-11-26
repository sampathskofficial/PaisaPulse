package com.paisapulse.budget

import com.paisapulse.testutil.tx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class DayWindowTest {

    private val ist = ZoneId.of("Asia/Kolkata")
    private fun millis(dt: String, zone: ZoneId = ist) = LocalDateTime.parse(dt).atZone(zone).toInstant().toEpochMilli()

    @Test fun `payment one millisecond before midnight belongs to that day`() {
        val w = DayWindow(ist)
        val d = LocalDate.of(2026, 11, 21)
        val range = w.dayRange(d)
        val beforeMidnight = millis("2026-11-21T23:59:59.999")
        val atMidnight = millis("2026-11-22T00:00:00")
        assertTrue(beforeMidnight in range)
        assertFalse(atMidnight in range)
        assertEquals(d.plusDays(1), w.dateOf(atMidnight))
    }

    @Test fun `midnight rollover resets daily total without deleting history`() {
        val w = DayWindow(ist)
        val txs = listOf(
            tx(id = 1, amountRupees = 400, timestamp = millis("2026-11-21T23:58:00")),
            tx(id = 2, amountRupees = 60, timestamp = millis("2026-11-22T00:01:00")),
        )
        fun spent(d: LocalDate) = BudgetCalculator.netSpending(txs.filter { it.timestamp in w.dayRange(d) }, emptyList())
        assertEquals(40_000L, spent(LocalDate.of(2026, 11, 21)))
        assertEquals(6_000L, spent(LocalDate.of(2026, 11, 22)))
        assertEquals(2, txs.size)
    }

    @Test fun `timezone change re-buckets by new local date`() {
        val instant = millis("2026-11-21T22:30:00") // 22:30 IST
        assertEquals(LocalDate.of(2026, 11, 21), DayWindow(ist).dateOf(instant))
        // Traveller now in Dubai (UTC+4): same instant is 21:00 the same day.
        assertEquals(LocalDate.of(2026, 11, 21), DayWindow(ZoneId.of("Asia/Dubai")).dateOf(instant))
        // Traveller in Tokyo (UTC+9): same instant is 02:00 the next day.
        assertEquals(LocalDate.of(2026, 11, 22), DayWindow(ZoneId.of("Asia/Tokyo")).dateOf(instant))
    }

    @Test fun `custom day start hour shifts the budget day`() {
        val w = DayWindow(ist, startHour = 4)
        assertEquals(LocalDate.of(2026, 11, 21), w.dateOf(millis("2026-11-22T03:30:00")))
        assertEquals(LocalDate.of(2026, 11, 22), w.dateOf(millis("2026-11-22T04:00:00")))
    }

    @Test fun `daylight saving day has 23 hours`() {
        val ny = ZoneId.of("America/New_York")
        val r = DayWindow(ny).dayRange(LocalDate.of(2026, 3, 8))
        assertEquals(23L * 3_600_000, r.end - r.start)
    }

    @Test fun `week starts on monday and month covers whole month`() {
        val w = DayWindow(ist)
        val week = w.weekRange(LocalDate.of(2026, 11, 21)) // Saturday
        assertEquals(w.startOf(LocalDate.of(2026, 11, 16)), week.start)
        assertEquals(w.startOf(LocalDate.of(2026, 11, 23)), week.end)
        val month = w.monthRange(LocalDate.of(2026, 2, 10))
        assertEquals(w.startOf(LocalDate.of(2026, 2, 1)), month.start)
        assertEquals(w.startOf(LocalDate.of(2026, 3, 1)), month.end)
    }
}
