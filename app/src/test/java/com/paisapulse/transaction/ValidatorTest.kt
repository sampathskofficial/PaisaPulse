package com.paisapulse.transaction

import com.paisapulse.domain.model.TxStatus
import com.paisapulse.domain.model.TxType
import com.paisapulse.parser.NotificationKind
import com.paisapulse.parser.ParsedNotification
import org.junit.Assert.assertEquals
import org.junit.Test

class ValidatorTest {

    private val validator = TransactionValidator()

    private fun parsed(kind: NotificationKind, amount: Long? = 5_000, confidence: Int = 90) = ParsedNotification(
        sourcePackage = "p", sourceAppName = "P", kind = kind, amountPaise = amount, merchant = "M",
        transactionRef = null, bankRef = null, timestamp = 0, confidence = confidence, notificationKey = "k", appPatternMatched = true,
    )

    @Test fun `confident success is confirmed outgoing payment`() {
        val r = validator.validate(parsed(NotificationKind.PAYMENT_SUCCESS)) as ValidationResult.Accepted
        assertEquals(TxStatus.CONFIRMED, r.status)
        assertEquals(TxType.PAYMENT, r.type)
    }

    @Test fun `low confidence success is pending not confirmed`() {
        val r = validator.validate(parsed(NotificationKind.PAYMENT_SUCCESS, confidence = 40)) as ValidationResult.Accepted
        assertEquals(TxStatus.PENDING, r.status)
    }

    @Test fun `pending kind is pending`() {
        val r = validator.validate(parsed(NotificationKind.PAYMENT_PENDING)) as ValidationResult.Accepted
        assertEquals(TxStatus.PENDING, r.status)
    }

    @Test fun `refund accepted as pending refund until matched`() {
        val r = validator.validate(parsed(NotificationKind.REFUND_COMPLETED)) as ValidationResult.Accepted
        assertEquals(TxType.REFUND, r.type)
        assertEquals(TxStatus.PENDING, r.status)
    }

    @Test fun `non payments are rejected with reason`() {
        val cases = mapOf(
            NotificationKind.PAYMENT_FAILED to RejectReason.FAILED,
            NotificationKind.INCOMING to RejectReason.INCOMING,
            NotificationKind.REQUEST to RejectReason.REQUEST,
            NotificationKind.CASHBACK to RejectReason.CASHBACK,
            NotificationKind.PROMOTIONAL to RejectReason.PROMOTIONAL,
            NotificationKind.REMINDER to RejectReason.REMINDER,
            NotificationKind.BALANCE to RejectReason.BALANCE,
            NotificationKind.SENSITIVE to RejectReason.SENSITIVE_CONTENT,
            NotificationKind.REFUND_PENDING to RejectReason.REFUND_NOT_COMPLETED,
            NotificationKind.UNKNOWN to RejectReason.NOT_A_PAYMENT,
        )
        cases.forEach { (kind, reason) ->
            assertEquals(kind.name, ValidationResult.Rejected(reason), validator.validate(parsed(kind)))
        }
    }

    @Test fun `missing or absurd amounts are rejected`() {
        assertEquals(ValidationResult.Rejected(RejectReason.MISSING_AMOUNT), validator.validate(parsed(NotificationKind.PAYMENT_SUCCESS, amount = null)))
        assertEquals(ValidationResult.Rejected(RejectReason.AMOUNT_OUT_OF_RANGE), validator.validate(parsed(NotificationKind.PAYMENT_SUCCESS, amount = 0)))
        assertEquals(
            ValidationResult.Rejected(RejectReason.AMOUNT_OUT_OF_RANGE),
            validator.validate(parsed(NotificationKind.PAYMENT_SUCCESS, amount = TransactionValidator.MAX_AMOUNT_PAISE + 1)),
        )
    }
}
