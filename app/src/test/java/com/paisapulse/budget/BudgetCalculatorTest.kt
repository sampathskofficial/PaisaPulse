package com.paisapulse.budget

import com.paisapulse.domain.model.TxStatus
import com.paisapulse.domain.model.TxType
import com.paisapulse.testutil.Fixtures.T0
import com.paisapulse.testutil.tx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetCalculatorTest {

    private val t = BudgetThresholds(50, 80)

    @Test fun `spec example 500 limit 180 spent`() {
        val s = BudgetCalculator.summarize(50_000, 18_000, t)
        assertEquals(32_000L, s.remainingPaise)
        assertEquals(36, s.percentUsed)
        assertEquals(BudgetLevel.NORMAL, s.level)
    }

    @Test fun `overspending is not clamped`() {
        val s = BudgetCalculator.summarize(50_000, 65_000, t)
        assertEquals(65_000L, s.spentPaise)
        assertEquals(-15_000L, s.remainingPaise)
        assertEquals(15_000L, s.overspentPaise)
        assertEquals(130, s.percentUsed)
        assertEquals(BudgetLevel.EXCEEDED, s.level)
        assertEquals(1f, s.progressFraction)
    }

    @Test fun `level boundaries are exact`() {
        assertEquals(BudgetLevel.NORMAL, BudgetCalculator.levelFor(50_000, 24_999, t))
        assertEquals(BudgetLevel.AWARE, BudgetCalculator.levelFor(50_000, 25_000, t))
        assertEquals(BudgetLevel.AWARE, BudgetCalculator.levelFor(50_000, 39_999, t))
        assertEquals(BudgetLevel.WARNING, BudgetCalculator.levelFor(50_000, 40_000, t))
        assertEquals(BudgetLevel.WARNING, BudgetCalculator.levelFor(50_000, 49_999, t))
        assertEquals(BudgetLevel.EXCEEDED, BudgetCalculator.levelFor(50_000, 50_000, t))
    }

    @Test fun `custom thresholds apply`() {
        val custom = BudgetThresholds(30, 60)
        assertEquals(BudgetLevel.WARNING, BudgetCalculator.levelFor(10_000, 6_000, custom))
    }

    @Test fun `zero budget with spending is exceeded`() {
        assertEquals(BudgetLevel.EXCEEDED, BudgetCalculator.summarize(0, 1, t).level)
        assertEquals(BudgetLevel.NORMAL, BudgetCalculator.summarize(0, 0, t).level)
    }

    @Test fun `net spending counts only confirmed outgoing payments`() {
        val list = listOf(
            tx(id = 1, amountRupees = 100, timestamp = T0),
            tx(id = 2, amountRupees = 50, timestamp = T0, status = TxStatus.PENDING),
            tx(id = 3, amountRupees = 70, timestamp = T0, status = TxStatus.FAILED),
            tx(id = 4, amountRupees = 30, timestamp = T0, status = TxStatus.DISMISSED),
            tx(id = 5, amountRupees = 20, timestamp = T0, manual = true),
        )
        assertEquals(12_000L, BudgetCalculator.netSpending(list, emptyList()))
    }

    @Test fun `matched refund reduces spending and is never an extra expense`() {
        val payment = tx(id = 1, amountRupees = 149, timestamp = T0)
        val refund = tx(id = 2, amountRupees = 149, timestamp = T0 + 1000, type = TxType.REFUND, matched = 1)
        assertEquals(0L, BudgetCalculator.netSpending(listOf(payment, refund), listOf(refund)))
    }

    @Test fun `partial refund and over refund are capped`() {
        val payment = tx(id = 1, amountRupees = 200, timestamp = T0)
        val partial = tx(id = 2, amountRupees = 50, timestamp = T0, type = TxType.REFUND, matched = 1)
        assertEquals(15_000L, BudgetCalculator.netSpending(listOf(payment), listOf(partial)))
        val huge = tx(id = 3, amountRupees = 500, timestamp = T0, type = TxType.REFUND, matched = 1)
        assertEquals(0L, BudgetCalculator.netSpending(listOf(payment), listOf(huge)))
    }

    @Test fun `unmatched or pending refunds do not change spending`() {
        val payment = tx(id = 1, amountRupees = 200, timestamp = T0)
        val unmatched = tx(id = 2, amountRupees = 200, timestamp = T0, type = TxType.REFUND, status = TxStatus.PENDING)
        assertEquals(20_000L, BudgetCalculator.netSpending(listOf(payment, unmatched), listOf(unmatched)))
    }

    @Test fun `progress fraction is display only and bounded`() {
        assertTrue(BudgetCalculator.summarize(50_000, 10_000, t).progressFraction in 0.19f..0.21f)
    }
}
