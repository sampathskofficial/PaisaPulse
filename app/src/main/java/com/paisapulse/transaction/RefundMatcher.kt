package com.paisapulse.transaction

import com.paisapulse.domain.model.Transaction
import com.paisapulse.domain.model.TxDirection
import com.paisapulse.domain.model.TxStatus
import com.paisapulse.domain.model.TxType
import com.paisapulse.parser.UpiTextAnalyzer

/**
 * Matches a detected refund to the original outgoing payment.
 *
 * A match is made only when it is unambiguous:
 *  - the refund carries the original payment's reference, or
 *  - exactly one confirmed payment to the same payee, for the same amount, exists in the look-back window.
 * Otherwise the refund stays unmatched (PENDING) and the user can link it manually.
 *
 * Current limitation: partial refunds are only matched via a shared reference.
 */
class RefundMatcher(private val lookbackMillis: Long = DEFAULT_LOOKBACK_MILLIS) {

    fun findOriginal(refund: Transaction, candidates: List<Transaction>, alreadyRefunded: Map<Long, Long> = emptyMap()): Transaction? {
        val eligible = candidates.filter {
            it.type == TxType.PAYMENT &&
                it.direction == TxDirection.OUTGOING &&
                it.status == TxStatus.CONFIRMED &&
                it.timestamp <= refund.timestamp &&
                refund.timestamp - it.timestamp <= lookbackMillis &&
                (it.amountPaise - (alreadyRefunded[it.id] ?: 0L)) >= refund.amountPaise
        }
        refund.transactionRef?.let { ref ->
            eligible.firstOrNull { it.transactionRef.equals(ref, ignoreCase = true) }?.let { return it }
        }
        val key = UpiTextAnalyzer.merchantKey(refund.merchant)
        if (key.isEmpty()) return null
        val exact = eligible.filter {
            it.amountPaise == refund.amountPaise && UpiTextAnalyzer.merchantKey(it.merchant) == key
        }
        return exact.singleOrNull()
    }

    /** Candidate originals a user can pick from when reconciling manually. */
    fun manualCandidates(refund: Transaction, candidates: List<Transaction>): List<Transaction> =
        candidates.filter {
            it.type == TxType.PAYMENT && it.direction == TxDirection.OUTGOING &&
                it.status == TxStatus.CONFIRMED && it.amountPaise >= refund.amountPaise &&
                it.timestamp <= refund.timestamp && refund.timestamp - it.timestamp <= lookbackMillis
        }.sortedByDescending { it.timestamp }

    companion object {
        const val DEFAULT_LOOKBACK_MILLIS = 45L * 24 * 60 * 60 * 1000
    }
}
