package com.paisapulse.transaction

import com.paisapulse.domain.model.Transaction
import com.paisapulse.domain.model.TxStatus
import com.paisapulse.parser.RawNotification
import com.paisapulse.parser.UpiTextAnalyzer
import java.security.MessageDigest
import kotlin.math.abs

enum class DuplicateReason { TRANSACTION_REF, BANK_REF, FINGERPRINT, NOTIFICATION_KEY, CROSS_CHANNEL, SIMILARITY }

sealed interface DedupDecision {
    data object Unique : DedupDecision
    /** Certainly the same payment (shared reference / identical fingerprint / same notification slot). */
    data class Duplicate(val existing: Transaction, val reason: DuplicateReason) : DedupDecision
    /** Looks alike (amount + time + payee) but cannot be proven identical. User decides. */
    data class PossibleDuplicate(val existing: Transaction) : DedupDecision
}

/**
 * De-duplication hierarchy:
 *  1. UPI transaction reference      -> duplicate
 *  2. Bank reference                 -> duplicate
 *  3. Fingerprint / notification slot -> duplicate
 *  4. Amount + time window + payee   -> POSSIBLE duplicate only (never auto-merged)
 *
 * Two transactions carrying *different* references are always treated as distinct,
 * even if amount, time and payee match.
 */
class DeduplicationEngine {

    fun evaluate(
        candidate: Transaction,
        existing: List<Transaction>,
        windowMillis: Long,
        crossChannelWindowMillis: Long = DEFAULT_CROSS_CHANNEL_WINDOW,
    ): DedupDecision {
        val others = existing.filter { it.id != candidate.id && it.type == candidate.type && it.status != TxStatus.DISMISSED }

        candidate.transactionRef?.let { ref ->
            others.firstOrNull { it.transactionRef.equals(ref, ignoreCase = true) }
                ?.let { return DedupDecision.Duplicate(it, DuplicateReason.TRANSACTION_REF) }
        }
        candidate.bankRef?.let { ref ->
            others.firstOrNull { it.bankRef.equals(ref, ignoreCase = true) }
                ?.let { return DedupDecision.Duplicate(it, DuplicateReason.BANK_REF) }
        }
        // Only reference-derived fingerprints are definitive; similarity fingerprints never auto-merge.
        candidate.fingerprint?.takeIf { it.startsWith(Fingerprints.REF_PREFIX) }?.let { fp ->
            others.firstOrNull { it.fingerprint == fp }
                ?.let { return DedupDecision.Duplicate(it, DuplicateReason.FINGERPRINT) }
        }

        // The same payment reported by a payment app AND by the bank SMS: amounts match, close in time,
        // and the other record has not already been paired with a different message. References that
        // exist on both sides must agree (handled above); conflicting references mean distinct payments.
        if (candidate.channel != com.paisapulse.domain.model.Channel.MANUAL) {
            others.filter {
                it.channel != candidate.channel && it.channel != com.paisapulse.domain.model.Channel.MANUAL &&
                    it.pairedSource == null && it.amountPaise == candidate.amountPaise &&
                    it.status != TxStatus.FAILED && abs(it.timestamp - candidate.timestamp) <= crossChannelWindowMillis &&
                    !(candidate.hasAnyRef && it.hasAnyRef && !sharesRef(candidate, it))
            }.minByOrNull { abs(it.timestamp - candidate.timestamp) }
                ?.let { return DedupDecision.Duplicate(it, DuplicateReason.CROSS_CHANNEL) }
        }

        val inWindow = others.filter {
            it.amountPaise == candidate.amountPaise && abs(it.timestamp - candidate.timestamp) <= windowMillis
        }

        val candidateKey = UpiTextAnalyzer.merchantKey(candidate.merchant)
        candidate.sourceNotificationKey?.let { key ->
            inWindow.firstOrNull {
                it.sourcePackage == candidate.sourcePackage && it.sourceNotificationKey == key &&
                    UpiTextAnalyzer.merchantKey(it.merchant) == candidateKey
            }
                ?.let { return DedupDecision.Duplicate(it, DuplicateReason.NOTIFICATION_KEY) }
        }

        val similar = inWindow.firstOrNull { other ->
            val bothHaveRefs = candidate.hasAnyRef && other.hasAnyRef
            if (bothHaveRefs) return@firstOrNull false // different refs = different payments
            val otherKey = UpiTextAnalyzer.merchantKey(other.merchant)
            candidateKey.isEmpty() || otherKey.isEmpty() || candidateKey == otherKey ||
                candidateKey.contains(otherKey) || otherKey.contains(candidateKey)
        }
        return if (similar != null) DedupDecision.PossibleDuplicate(similar) else DedupDecision.Unique
    }

    private val Transaction.hasAnyRef get() = transactionRef != null || bankRef != null

    private fun sharesRef(a: Transaction, b: Transaction): Boolean {
        val ra = setOfNotNull(a.transactionRef?.uppercase(), a.bankRef?.uppercase())
        val rb = setOfNotNull(b.transactionRef?.uppercase(), b.bankRef?.uppercase())
        return ra.any { it in rb }
    }

    companion object {
        /** Bank SMS can lag the app notification by a few minutes. */
        const val DEFAULT_CROSS_CHANNEL_WINDOW = 5L * 60 * 1000
    }
}

object Fingerprints {

    const val REF_PREFIX = "r:"
    const val SIMILARITY_PREFIX = "s:"

    /** Identifies a payment independent of which notification reported it. */
    fun transaction(
        sourcePackage: String,
        transactionRef: String?,
        bankRef: String?,
        amountPaise: Long,
        merchant: String?,
        timestamp: Long,
    ): String {
        return when {
            transactionRef != null -> REF_PREFIX + sha256("ref|${transactionRef.uppercase()}")
            bankRef != null -> REF_PREFIX + sha256("bank|${bankRef.uppercase()}")
            else -> SIMILARITY_PREFIX + sha256("$sourcePackage|$amountPaise|${UpiTextAnalyzer.merchantKey(merchant)}|${timestamp / 60_000}")
        }
    }

    /**
     * Identifies one rendering of one notification. Re-posts of identical content (which Android
     * delivers on every update) hash the same and are skipped; a status change hashes differently.
     */
    fun notification(n: RawNotification): String =
        sha256("${n.packageName}|${n.key}|${UpiTextAnalyzer.normalize(n.combinedText).lowercase()}")

    private fun sha256(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
