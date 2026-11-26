package com.paisapulse.budget

import com.paisapulse.domain.model.Transaction
import com.paisapulse.domain.model.TxStatus
import com.paisapulse.domain.model.TxType

enum class BudgetLevel { NORMAL, AWARE, WARNING, EXCEEDED }

data class BudgetThresholds(val awarePercent: Int = 50, val warningPercent: Int = 80) {
    init {
        require(awarePercent in 1..99) { "awarePercent must be 1..99" }
        require(warningPercent in 1..99) { "warningPercent must be 1..99" }
    }
}

data class BudgetSummary(
    val limitPaise: Long,
    val spentPaise: Long,
    /** limit - spent. Negative when over budget - never clamped. */
    val remainingPaise: Long,
    /** Whole percent of the limit used; can exceed 100. */
    val percentUsed: Int,
    val overspentPaise: Long,
    val level: BudgetLevel,
) {
    val isExceeded get() = level == BudgetLevel.EXCEEDED
    /** 0..1 fill for progress bars (display only; never used for money math). */
    val progressFraction: Float
        get() = if (limitPaise <= 0) (if (spentPaise > 0) 1f else 0f)
        else (spentPaise.toDouble() / limitPaise).coerceIn(0.0, 1.0).toFloat()
}

/** Pure budget math in integer paise. */
object BudgetCalculator {

    /**
     * Net spending = confirmed outgoing payments - confirmed refunds matched to those payments.
     * Each payment's refund deduction is capped at the payment amount, so a refund can never
     * create negative spending or be counted as an extra expense.
     *
     * @param payments any transactions; only counted expenses are used.
     * @param refunds any transactions; only CONFIRMED REFUNDs whose original is in [payments] are used.
     */
    fun netSpending(payments: List<Transaction>, refunds: List<Transaction>): Long {
        val counted = payments.filter { it.isCountedExpense }
        if (counted.isEmpty()) return 0
        val refundByOriginal = refunds
            .filter { it.type == TxType.REFUND && it.status == TxStatus.CONFIRMED && it.matchedTransactionId != null }
            .groupBy { it.matchedTransactionId!! }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
        return counted.sumOf { tx -> tx.amountPaise - minOf(refundByOriginal[tx.id] ?: 0L, tx.amountPaise) }
    }

    /** Net amount of a single payment after its matched refunds. */
    fun netAmount(payment: Transaction, refunds: List<Transaction>): Long {
        val refunded = refunds.filter {
            it.type == TxType.REFUND && it.status == TxStatus.CONFIRMED && it.matchedTransactionId == payment.id
        }.sumOf { it.amountPaise }
        return payment.amountPaise - minOf(refunded, payment.amountPaise)
    }

    fun summarize(limitPaise: Long, spentPaise: Long, thresholds: BudgetThresholds): BudgetSummary {
        val remaining = limitPaise - spentPaise
        val percent = when {
            limitPaise > 0 -> ((spentPaise * 100) / limitPaise).toInt()
            spentPaise > 0 -> 100
            else -> 0
        }
        val level = levelFor(limitPaise, spentPaise, thresholds)
        return BudgetSummary(
            limitPaise = limitPaise,
            spentPaise = spentPaise,
            remainingPaise = remaining,
            percentUsed = percent,
            overspentPaise = if (remaining < 0) -remaining else 0,
            level = level,
        )
    }

    /** Level using exact integer comparison (spent*100 vs limit*threshold) - no rounding surprises. */
    fun levelFor(limitPaise: Long, spentPaise: Long, t: BudgetThresholds): BudgetLevel {
        if (limitPaise <= 0) return if (spentPaise > 0) BudgetLevel.EXCEEDED else BudgetLevel.NORMAL
        val scaled = spentPaise * 100
        return when {
            spentPaise >= limitPaise -> BudgetLevel.EXCEEDED
            scaled >= limitPaise * t.warningPercent -> BudgetLevel.WARNING
            scaled >= limitPaise * t.awarePercent -> BudgetLevel.AWARE
            else -> BudgetLevel.NORMAL
        }
    }
}
