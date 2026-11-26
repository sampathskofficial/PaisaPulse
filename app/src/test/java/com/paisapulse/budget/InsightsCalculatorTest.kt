package com.paisapulse.budget

import com.paisapulse.domain.model.Category
import com.paisapulse.domain.model.TxStatus
import com.paisapulse.domain.model.TxType
import com.paisapulse.testutil.tx
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class InsightsCalculatorTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val w = DayWindow(zone)
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()

    @Test fun `aggregates today week month average highest and breakdowns`() {
        val today = LocalDate.of(2026, 11, 21) // Saturday
        val txs = listOf(
            tx(id = 1, amountRupees = 100, timestamp = at("2026-11-21T09:00"), category = Category.FOOD, source = "a").copy(sourceAppName = "PhonePe"),
            tx(id = 2, amountRupees = 300, timestamp = at("2026-11-17T12:00"), category = Category.SHOPPING).copy(sourceAppName = "Paytm"),
            tx(id = 3, amountRupees = 200, timestamp = at("2026-11-02T12:00"), category = Category.FOOD).copy(sourceAppName = "PhonePe"),
            tx(id = 4, amountRupees = 999, timestamp = at("2026-11-20T12:00"), status = TxStatus.PENDING),
            tx(id = 5, amountRupees = 50, timestamp = at("2026-11-21T10:00"), type = TxType.REFUND, matched = 1),
        )
        val refunds = txs.filter { it.type == TxType.REFUND }
        val i = InsightsCalculator.compute(today, w, txs, refunds)

        assertEquals(5_000L, i.todayPaise) // 100 - 50 refund
        assertEquals(35_000L, i.weekPaise) // Mon 16 .. Sat 21
        assertEquals(55_000L, i.monthPaise)
        assertEquals(55_000L / 21, i.averageDailyPaise)
        assertEquals(DayTotal(LocalDate.of(2026, 11, 17), 30_000), i.highestDay)
        assertEquals(7, i.lastSevenDays.size)
        assertEquals(today, i.lastSevenDays.last().date)
        assertEquals(listOf(Category.SHOPPING, Category.FOOD), i.byCategory.map { it.key })
        assertEquals(25_000L, i.byCategory.first { it.key == Category.FOOD }.amountPaise)
        assertEquals(setOf("Paytm", "PhonePe"), i.bySource.map { it.key }.toSet())
        assertEquals(3, i.monthTransactionCount)
    }

    @Test fun `empty data gives zeroes`() {
        val i = InsightsCalculator.compute(LocalDate.of(2026, 11, 1), w, emptyList(), emptyList())
        assertEquals(0L, i.monthPaise)
        assertEquals(null, i.highestDay)
        assertEquals(0L, i.averageDailyPaise)
    }
}
