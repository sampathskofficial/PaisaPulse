package com.paisapulse.transaction

import com.paisapulse.domain.model.TxDirection
import com.paisapulse.domain.model.TxStatus
import com.paisapulse.domain.model.TxType
import com.paisapulse.parser.NotificationKind
import com.paisapulse.parser.ParsedNotification

enum class RejectReason {
    SENSITIVE_CONTENT, FAILED, INCOMING, REQUEST, CASHBACK, REMINDER, BALANCE, PROMOTIONAL,
    REFUND_NOT_COMPLETED, MISSING_AMOUNT, AMOUNT_OUT_OF_RANGE, NOT_A_PAYMENT,
}

sealed interface ValidationResult {
    data class Accepted(val status: TxStatus, val type: TxType, val direction: TxDirection) : ValidationResult
    data class Rejected(val reason: RejectReason) : ValidationResult
}

/**
 * Decides whether parsed data is a real, countable outgoing payment.
 * Uncertain payments are accepted as PENDING - never silently confirmed.
 */
class TransactionValidator(
    private val minConfirmedConfidence: Int = DEFAULT_MIN_CONFIDENCE,
    private val maxAmountPaise: Long = MAX_AMOUNT_PAISE,
) {
    fun validate(p: ParsedNotification): ValidationResult {
        val reject = when (p.kind) {
            NotificationKind.SENSITIVE -> RejectReason.SENSITIVE_CONTENT
            NotificationKind.PAYMENT_FAILED -> RejectReason.FAILED
            NotificationKind.INCOMING -> RejectReason.INCOMING
            NotificationKind.REQUEST -> RejectReason.REQUEST
            NotificationKind.CASHBACK -> RejectReason.CASHBACK
            NotificationKind.REMINDER -> RejectReason.REMINDER
            NotificationKind.BALANCE -> RejectReason.BALANCE
            NotificationKind.PROMOTIONAL -> RejectReason.PROMOTIONAL
            NotificationKind.REFUND_PENDING -> RejectReason.REFUND_NOT_COMPLETED
            NotificationKind.UNKNOWN -> RejectReason.NOT_A_PAYMENT
            NotificationKind.PAYMENT_SUCCESS, NotificationKind.PAYMENT_PENDING, NotificationKind.REFUND_COMPLETED -> null
        }
        if (reject != null) return ValidationResult.Rejected(reject)

        val amount = p.amountPaise ?: return ValidationResult.Rejected(RejectReason.MISSING_AMOUNT)
        if (amount <= 0 || amount > maxAmountPaise) return ValidationResult.Rejected(RejectReason.AMOUNT_OUT_OF_RANGE)

        return when (p.kind) {
            NotificationKind.REFUND_COMPLETED ->
                // Refund status is decided later by the RefundMatcher (CONFIRMED only when matched).
                ValidationResult.Accepted(TxStatus.PENDING, TxType.REFUND, TxDirection.INCOMING)
            NotificationKind.PAYMENT_SUCCESS -> {
                val status = if (p.confidence >= minConfirmedConfidence) TxStatus.CONFIRMED else TxStatus.PENDING
                ValidationResult.Accepted(status, TxType.PAYMENT, TxDirection.OUTGOING)
            }
            else -> ValidationResult.Accepted(TxStatus.PENDING, TxType.PAYMENT, TxDirection.OUTGOING)
        }
    }

    companion object {
        const val DEFAULT_MIN_CONFIDENCE = 60
        /** ₹10,00,000 - well above standard UPI per-transaction limits. */
        const val MAX_AMOUNT_PAISE = 10_00_000L * 100
    }
}
