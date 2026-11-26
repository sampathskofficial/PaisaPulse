package com.paisapulse.budget

import com.paisapulse.domain.model.Category
import com.paisapulse.domain.model.Transaction
import java.time.LocalDate

data class DayTotal(val date: LocalDate, val netPaise: Long)
data class Share<T>(val key: T, val amountPaise: Long, val count: Int)

data class Insights(
    val todayPaise: Long,
    val weekPaise: Long,
    val monthPaise: Long,
    /** Month spend / days elapsed in month (integer paise, floor). */
    val averageDailyPaise: Long,
    val highestDay: DayTotal?,
    val lastSevenDays: List<DayTotal>,
    val byCategory: List<Share<Category>>,
    val bySource: List<Share<String>>,
    val monthTransactionCount: Int,
)

/** Local analytics derived purely from stored transactions. */
object InsightsCalculator {

    /**
     * @param transactions every transaction whose timestamp may fall in the current week or month.
     * @param refunds confirmed refunds (matched to any payment).
     */
    fun compute(today: LocalDate, window: DayWindow, transactions: List<Transaction>, refunds: List<Transaction>): Insights {
        val expenses = transactions.filter { it.isCountedExpense }
        val netByTx = expenses.associateWith { BudgetCalculator.netAmount(it, refunds) }

        fun sumIn(range: TimeRange) = netByTx.entries.filter { it.key.timestamp in range }.sumOf { it.value }

        val monthRange = window.monthRange(today)
        val monthEntries = netByTx.entries.filter { it.key.timestamp in monthRange }
        val monthTotal = monthEntries.sumOf { it.value }

        val dailyTotals: Map<LocalDate, Long> = netByTx.entries
            .groupBy({ window.dateOf(it.key.timestamp) }, { it.value })
            .mapValues { it.value.sum() }

        val daysElapsed = today.dayOfMonth.toLong().coerceAtLeast(1)
        val highest = dailyTotals
            .filterKeys { !it.isBefore(today.withDayOfMonth(1)) && !it.isAfter(today) }
            .maxByOrNull { it.value }
            ?.takeIf { it.value > 0 }
            ?.let { DayTotal(it.key, it.value) }

        val lastSeven = (6 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            DayTotal(d, dailyTotals[d] ?: 0L)
        }

        val byCategory = monthEntries.groupBy { it.key.category }
            .map { (cat, list) -> Share(cat, list.sumOf { it.value }, list.size) }
            .filter { it.amountPaise > 0 }
            .sortedByDescending { it.amountPaise }

        val bySource = monthEntries.groupBy { it.key.sourceAppName }
            .map { (src, list) -> Share(src, list.sumOf { it.value }, list.size) }
            .filter { it.amountPaise > 0 }
            .sortedByDescending { it.amountPaise }

        return Insights(
            todayPaise = sumIn(window.dayRange(today)),
            weekPaise = sumIn(window.weekRange(today)),
            monthPaise = monthTotal,
            averageDailyPaise = monthTotal / daysElapsed,
            highestDay = highest,
            lastSevenDays = lastSeven,
            byCategory = byCategory,
            bySource = bySource,
            monthTransactionCount = monthEntries.size,
        )
    }
}
