package com.paisapulse.data

import com.paisapulse.budget.TimeRange
import com.paisapulse.database.AppDatabase
import com.paisapulse.database.MerchantRuleEntity
import com.paisapulse.database.ProcessedNotificationEntity
import com.paisapulse.database.TransactionEntity
import com.paisapulse.domain.model.Category
import com.paisapulse.domain.model.Transaction
import com.paisapulse.domain.model.TxDirection
import com.paisapulse.domain.model.TxStatus
import com.paisapulse.domain.model.TxType
import com.paisapulse.repository.TransactionFilter
import com.paisapulse.repository.TransactionRepository
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomTransactionRepository(private val db: AppDatabase) : TransactionRepository {

    private val dao = db.transactionDao()
    private val processedDao = db.processedNotificationDao()
    private val ruleDao = db.merchantRuleDao()

    override fun observeAll(): Flow<List<Transaction>> = dao.observeAll().map { it.map(::toDomain) }

    override fun observeFiltered(filter: TransactionFilter): Flow<List<Transaction>> =
        dao.observeFiltered(
            start = filter.range?.start,
            end = filter.range?.end,
            category = filter.category?.name,
            source = filter.sourcePackage,
            query = filter.query?.trim()?.takeIf { it.isNotEmpty() },
        ).map { it.map(::toDomain) }

    override fun observeBetween(range: TimeRange): Flow<List<Transaction>> =
        dao.observeBetween(range.start, range.end).map { it.map(::toDomain) }

    override fun observeById(id: Long): Flow<Transaction?> = dao.observeById(id).map { it?.let(::toDomain) }

    override fun observeRecent(limit: Int): Flow<List<Transaction>> = dao.observeRecent(limit).map { it.map(::toDomain) }

    override fun observePendingCount(): Flow<Int> = dao.observePendingCount()

    override fun observeMatchedRefunds(): Flow<List<Transaction>> = dao.observeMatchedRefunds().map { it.map(::toDomain) }

    override suspend fun insert(tx: Transaction): Long = dao.insert(toEntity(tx.copy(id = 0)))

    override suspend fun update(tx: Transaction) = dao.update(toEntity(tx))

    override suspend fun delete(id: Long) {
        db.withTransaction {
            dao.unlinkReferencesTo(id)
            dao.delete(id)
        }
    }

    override suspend fun deleteAll() {
        db.withTransaction {
            dao.deleteAll()
            processedDao.deleteAll()
            ruleDao.deleteAll()
        }
    }

    override suspend fun getById(id: Long): Transaction? = dao.getById(id)?.let(::toDomain)

    override suspend fun getBetween(range: TimeRange): List<Transaction> =
        dao.getBetween(range.start, range.end).map(::toDomain)

    override suspend fun findByReference(transactionRef: String?, bankRef: String?): List<Transaction> {
        if (transactionRef == null && bankRef == null) return emptyList()
        return dao.findByReference(transactionRef, bankRef).map(::toDomain)
    }

    override suspend fun getRefundsFor(paymentIds: List<Long>): List<Transaction> {
        if (paymentIds.isEmpty()) return emptyList()
        // SQLite caps bound parameters; chunk defensively.
        return paymentIds.chunked(500).flatMap { dao.getRefundsFor(it) }.map(::toDomain)
    }

    override suspend fun isNotificationProcessed(fingerprint: String): Boolean = processedDao.exists(fingerprint)

    override suspend fun markNotificationProcessed(fingerprint: String, at: Long) =
        processedDao.insert(ProcessedNotificationEntity(fingerprint, at))

    override suspend fun pruneProcessedNotifications(olderThan: Long) = processedDao.pruneBefore(olderThan)

    override suspend fun categoryRuleFor(merchantKey: String): Category? =
        ruleDao.get(merchantKey)?.let { enumOr(it.category, Category.OTHER) }

    override suspend fun setCategoryRule(merchantKey: String, category: Category) {
        if (merchantKey.isBlank()) return
        ruleDao.upsert(MerchantRuleEntity(merchantKey, category.name, System.currentTimeMillis()))
    }

    companion object {
        inline fun <reified E : Enum<E>> enumOr(name: String, default: E): E =
            runCatching { enumValueOf<E>(name) }.getOrDefault(default)

        fun toDomain(e: TransactionEntity) = Transaction(
            id = e.id,
            transactionRef = e.transactionRef,
            bankRef = e.bankRef,
            sourcePackage = e.sourcePackage,
            sourceAppName = e.sourceAppName,
            amountPaise = e.amountPaise,
            direction = enumOr(e.direction, TxDirection.OUTGOING),
            status = enumOr(e.status, TxStatus.PENDING),
            merchant = e.merchant,
            category = enumOr(e.category, Category.OTHER),
            timestamp = e.timestamp,
            detectedAt = e.detectedAt,
            confidence = e.confidence,
            type = enumOr(e.type, TxType.PAYMENT),
            isManual = e.isManual,
            fingerprint = e.fingerprint,
            matchedTransactionId = e.matchedTransactionId,
            userEdited = e.userEdited,
            note = e.note,
            sourceNotificationKey = e.sourceNotificationKey,
            pairedSource = e.pairedSource,
        )

        fun toEntity(t: Transaction) = TransactionEntity(
            id = t.id,
            transactionRef = t.transactionRef,
            bankRef = t.bankRef,
            sourcePackage = t.sourcePackage,
            sourceAppName = t.sourceAppName,
            amountPaise = t.amountPaise,
            direction = t.direction.name,
            status = t.status.name,
            merchant = t.merchant,
            category = t.category.name,
            timestamp = t.timestamp,
            detectedAt = t.detectedAt,
            confidence = t.confidence,
            type = t.type.name,
            isManual = t.isManual,
            fingerprint = t.fingerprint,
            matchedTransactionId = t.matchedTransactionId,
            userEdited = t.userEdited,
            note = t.note,
            sourceNotificationKey = t.sourceNotificationKey,
            pairedSource = t.pairedSource,
        )
    }
}
