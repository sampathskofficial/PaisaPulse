package com.paisapulse.transaction

import com.paisapulse.budget.TimeRange
import com.paisapulse.domain.model.Category
import com.paisapulse.domain.model.ManualSource
import com.paisapulse.domain.model.Transaction
import com.paisapulse.domain.model.TxDirection
import com.paisapulse.domain.model.TxStatus
import com.paisapulse.domain.model.TxType
import com.paisapulse.parser.UpiTextAnalyzer
import com.paisapulse.repository.TransactionRepository

/** User-initiated operations on transactions (manual entry, edits, review, refund reconciliation). */
class TransactionActions(
    private val repository: TransactionRepository,
    private val classifier: CategoryClassifier,
    private val refundMatcher: RefundMatcher,
    private val now: () -> Long = System::currentTimeMillis,
) {

    suspend fun addManual(amountPaise: Long, merchant: String, category: Category?, timestamp: Long, note: String?): Long {
        require(amountPaise > 0) { "Amount must be positive" }
        val name = merchant.trim().ifEmpty { "Manual expense" }
        val cat = category ?: classifier.classify(name)
        return repository.insert(
            Transaction(
                sourcePackage = ManualSource.PACKAGE,
                sourceAppName = ManualSource.NAME,
                amountPaise = amountPaise,
                direction = TxDirection.OUTGOING,
                status = TxStatus.CONFIRMED,
                merchant = name,
                category = cat,
                timestamp = timestamp,
                detectedAt = now(),
                confidence = 100,
                type = TxType.PAYMENT,
                isManual = true,
                note = note?.trim()?.takeIf { it.isNotEmpty() },
            ),
        )
    }

    /**
     * Saves user edits. Amount and time are editable only for manual entries (auto-detected values
     * come from the payment app). A changed category is remembered for that merchant.
     */
    suspend fun saveEdits(
        tx: Transaction,
        merchant: String,
        category: Category,
        note: String?,
        amountPaise: Long? = null,
        timestamp: Long? = null,
    ) {
        val name = merchant.trim().ifEmpty { tx.merchant }
        val updated = tx.copy(
            merchant = name,
            category = category,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            amountPaise = if (tx.isManual && amountPaise != null && amountPaise > 0) amountPaise else tx.amountPaise,
            timestamp = if (tx.isManual && timestamp != null) timestamp else tx.timestamp,
            userEdited = true,
        )
        repository.update(updated)
        if (category != tx.category && tx.type == TxType.PAYMENT) {
            repository.setCategoryRule(UpiTextAnalyzer.merchantKey(name), category)
        }
    }

    /** Count a pending payment (or "count separately" for a possible duplicate). */
    suspend fun confirm(tx: Transaction) {
        if (tx.type != TxType.PAYMENT) return
        repository.update(tx.copy(status = TxStatus.CONFIRMED, matchedTransactionId = null, userEdited = true))
    }

    /** Mark as not an expense (e.g. a confirmed duplicate). Kept for audit, never counted. */
    suspend fun dismiss(tx: Transaction) {
        repository.update(tx.copy(status = TxStatus.DISMISSED, userEdited = true))
    }

    suspend fun restore(tx: Transaction) {
        val status = if (tx.type == TxType.REFUND && tx.matchedTransactionId == null) TxStatus.PENDING else TxStatus.CONFIRMED
        repository.update(tx.copy(status = status, userEdited = true))
    }

    suspend fun delete(tx: Transaction) = repository.delete(tx.id)

    suspend fun deleteAll() = repository.deleteAll()

    suspend fun refundCandidates(refund: Transaction): List<Transaction> {
        val range = TimeRange(refund.timestamp - RefundMatcher.DEFAULT_LOOKBACK_MILLIS, refund.timestamp + 1)
        return refundMatcher.manualCandidates(refund, repository.getBetween(range))
    }

    suspend fun linkRefund(refund: Transaction, original: Transaction) {
        if (refund.type != TxType.REFUND || original.type != TxType.PAYMENT) return
        repository.update(
            refund.copy(status = TxStatus.CONFIRMED, matchedTransactionId = original.id, category = original.category, userEdited = true),
        )
    }

    suspend fun unlinkRefund(refund: Transaction) {
        if (refund.type != TxType.REFUND) return
        repository.update(refund.copy(status = TxStatus.PENDING, matchedTransactionId = null, userEdited = true))
    }
}
