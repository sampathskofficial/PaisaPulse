package com.paisapulse.domain.model

/** Direction of money relative to the user. */
enum class TxDirection { OUTGOING, INCOMING }

/**
 * Lifecycle status of a transaction.
 * Only [CONFIRMED] transactions are counted in budget totals.
 */
enum class TxStatus {
    /** Verified successful payment (or refund) - counted. */
    CONFIRMED,
    /** Uncertain: low confidence, still processing, possible duplicate or an unmatched refund. Not counted. */
    PENDING,
    /** Payment failed or was reversed by the app. Not counted. */
    FAILED,
    /** User decided this is not a real expense. Not counted. */
    DISMISSED,
}

enum class TxType { PAYMENT, REFUND }

enum class Channel { APP, SMS, MANUAL }

enum class Category(val label: String) {
    FOOD("Food"),
    GROCERIES("Groceries"),
    TRANSPORT("Transport"),
    SHOPPING("Shopping"),
    BILLS("Bills"),
    ENTERTAINMENT("Entertainment"),
    HEALTH("Health"),
    EDUCATION("Education"),
    TRAVEL("Travel"),
    OTHER("Other"),
}

/** Source identifiers for manually entered expenses. */
object ManualSource {
    const val PACKAGE = "manual"
    const val NAME = "Manual"
}

/**
 * Domain transaction. Money is always stored as integer paise (₹1 = 100 paise).
 * Raw notification text is never stored.
 */
data class Transaction(
    val id: Long = 0,
    /** UPI reference / UTR / RRN, when available. */
    val transactionRef: String? = null,
    /** Bank-side reference, when available. */
    val bankRef: String? = null,
    val sourcePackage: String,
    val sourceAppName: String,
    val amountPaise: Long,
    val direction: TxDirection,
    val status: TxStatus,
    val merchant: String,
    val category: Category,
    /** When the transaction happened (epoch millis). */
    val timestamp: Long,
    /** When PaisaPulse detected or recorded it (epoch millis). */
    val detectedAt: Long,
    /** 0..100 parser confidence. 100 for manual entries. */
    val confidence: Int,
    val type: TxType,
    val isManual: Boolean,
    /** Stable de-duplication fingerprint (null for manual entries). */
    val fingerprint: String? = null,
    /**
     * For a REFUND: the id of the original payment it reverses.
     * For a PENDING PAYMENT: the id of an existing transaction it may duplicate.
     */
    val matchedTransactionId: Long? = null,
    val userEdited: Boolean = false,
    val note: String? = null,
    /** Android notification key the transaction was derived from (not the content). */
    val sourceNotificationKey: String? = null,
    /** Name of a second channel that reported the same payment (e.g. "HDFC Bank SMS" for a PhonePe payment). */
    val pairedSource: String? = null,
) {
    val isCountedExpense: Boolean
        get() = status == TxStatus.CONFIRMED && type == TxType.PAYMENT && direction == TxDirection.OUTGOING

    val isPossibleDuplicate: Boolean
        get() = type == TxType.PAYMENT && status == TxStatus.PENDING && matchedTransactionId != null

    /** Detection channel - a payment usually appears once per channel (app notification + bank SMS). */
    val channel: Channel
        get() = when {
            isManual -> Channel.MANUAL
            sourcePackage == "sms" -> Channel.SMS
            else -> Channel.APP
        }

    val isUnmatchedRefund: Boolean
        get() = type == TxType.REFUND && matchedTransactionId == null
}
