package com.paisapulse.repository

import com.paisapulse.budget.BudgetCalculator
import com.paisapulse.budget.TimeRange
import com.paisapulse.domain.model.Category
import com.paisapulse.domain.model.Transaction
import kotlinx.coroutines.flow.Flow

data class TransactionFilter(
    val range: TimeRange? = null,
    val category: Category? = null,
    val sourcePackage: String? = null,
    val query: String? = null,
)

/** Storage abstraction used by the processing engine and the UI. */
interface TransactionRepository {
    fun observeAll(): Flow<List<Transaction>>
    fun observeFiltered(filter: TransactionFilter): Flow<List<Transaction>>
    fun observeBetween(range: TimeRange): Flow<List<Transaction>>
    fun observeById(id: Long): Flow<Transaction?>
    fun observeRecent(limit: Int): Flow<List<Transaction>>
    fun observePendingCount(): Flow<Int>
    /** All confirmed refunds that are matched to an original payment. */
    fun observeMatchedRefunds(): Flow<List<Transaction>>

    suspend fun insert(tx: Transaction): Long
    suspend fun update(tx: Transaction)
    suspend fun delete(id: Long)
    suspend fun deleteAll()

    suspend fun getById(id: Long): Transaction?
    suspend fun getBetween(range: TimeRange): List<Transaction>
    suspend fun findByReference(transactionRef: String?, bankRef: String?): List<Transaction>
    suspend fun getRefundsFor(paymentIds: List<Long>): List<Transaction>

    /** Processing fingerprints of notifications already handled (content hash, not content). */
    suspend fun isNotificationProcessed(fingerprint: String): Boolean
    suspend fun markNotificationProcessed(fingerprint: String, at: Long)
    suspend fun pruneProcessedNotifications(olderThan: Long)

    /** User-taught merchant -> category corrections. */
    suspend fun categoryRuleFor(merchantKey: String): Category?
    suspend fun setCategoryRule(merchantKey: String, category: Category)

    /** Net spending (confirmed payments minus matched refunds) within [range]. */
    suspend fun netSpending(range: TimeRange): Long {
        val payments = getBetween(range).filter { it.isCountedExpense }
        val refunds = getRefundsFor(payments.map { it.id })
        return BudgetCalculator.netSpending(payments, refunds)
    }
}
