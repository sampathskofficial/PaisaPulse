package com.paisapulse.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {

    @Insert
    suspend fun insert(entity: TransactionEntity): Long

    @Update
    suspend fun update(entity: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun delete(id: Long)

    /** Clears links pointing at a deleted transaction so refunds/duplicates become unmatched, not dangling. */
    @Query("UPDATE transactions SET matchedTransactionId = NULL, status = CASE WHEN type = 'REFUND' AND status = 'CONFIRMED' THEN 'PENDING' ELSE status END WHERE matchedTransactionId = :id")
    suspend fun unlinkReferencesTo(id: Long)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TransactionEntity>>

    @Query("SELECT COUNT(*) FROM transactions WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE id = :id")
    fun observeById(id: Long): Flow<TransactionEntity?>

    @Query("SELECT * FROM transactions WHERE timestamp >= :start AND timestamp < :end ORDER BY timestamp DESC")
    fun observeBetween(start: Long, end: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE timestamp >= :start AND timestamp < :end ORDER BY timestamp DESC")
    suspend fun getBetween(start: Long, end: Long): List<TransactionEntity>

    /** Search + date / category / source filters. Null parameters are ignored. */
    @Query(
        """
        SELECT * FROM transactions
        WHERE (:start IS NULL OR timestamp >= :start)
          AND (:end IS NULL OR timestamp < :end)
          AND (:category IS NULL OR category = :category)
          AND (:source IS NULL OR sourcePackage = :source)
          AND (:query IS NULL OR merchant LIKE '%' || :query || '%' OR note LIKE '%' || :query || '%'
               OR sourceAppName LIKE '%' || :query || '%')
        ORDER BY timestamp DESC
        """,
    )
    fun observeFiltered(start: Long?, end: Long?, category: String?, source: String?, query: String?): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE category = :category ORDER BY timestamp DESC")
    fun observeByCategory(category: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE sourcePackage = :source ORDER BY timestamp DESC")
    fun observeBySource(source: String): Flow<List<TransactionEntity>>

    @Query(
        """
        SELECT * FROM transactions
        WHERE (:ref IS NOT NULL AND transactionRef = :ref) OR (:bankRef IS NOT NULL AND bankRef = :bankRef)
        """,
    )
    suspend fun findByReference(ref: String?, bankRef: String?): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE fingerprint = :fingerprint")
    suspend fun findByFingerprint(fingerprint: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE type = 'REFUND' AND status = 'CONFIRMED' AND matchedTransactionId IN (:ids)")
    suspend fun getRefundsFor(ids: List<Long>): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE type = 'REFUND' AND status = 'CONFIRMED' AND matchedTransactionId IS NOT NULL")
    fun observeMatchedRefunds(): Flow<List<TransactionEntity>>

    /** Gross confirmed outgoing payments in a range (daily / monthly totals before refunds). */
    @Query(
        """
        SELECT COALESCE(SUM(amountPaise), 0) FROM transactions
        WHERE direction = 'OUTGOING' AND status = 'CONFIRMED' AND type = 'PAYMENT'
          AND timestamp >= :start AND timestamp < :end
        """,
    )
    suspend fun grossSpending(start: Long, end: Long): Long
}

@Dao
interface ProcessedNotificationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ProcessedNotificationEntity)

    @Query("SELECT EXISTS(SELECT 1 FROM processed_notifications WHERE fingerprint = :fingerprint)")
    suspend fun exists(fingerprint: String): Boolean

    @Query("DELETE FROM processed_notifications WHERE processedAt < :before")
    suspend fun pruneBefore(before: Long)

    @Query("DELETE FROM processed_notifications")
    suspend fun deleteAll()
}

@Dao
interface MerchantRuleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MerchantRuleEntity)

    @Query("SELECT * FROM merchant_rules WHERE merchantKey = :key")
    suspend fun get(key: String): MerchantRuleEntity?

    @Query("DELETE FROM merchant_rules")
    suspend fun deleteAll()
}
