package com.paisapulse.parser

/**
 * The minimum notification data PaisaPulse reads from a supported app's notification.
 * It is held in memory only while processing and never persisted.
 */
data class RawNotification(
    val packageName: String,
    val title: String?,
    val text: String?,
    val bigText: String?,
    val subText: String?,
    /** StatusBarNotification.postTime (epoch millis). */
    val postedAt: Long,
    /** StatusBarNotification.key - stable id for a single notification slot. */
    val key: String,
    val isOngoing: Boolean = false,
    val isGroupSummary: Boolean = false,
) {
    /** Title + the most complete body text, de-duplicated. */
    val combinedText: String
        get() {
            val body = when {
                bigText.isNullOrBlank() -> text
                text.isNullOrBlank() -> bigText
                bigText.length >= text.length -> bigText
                else -> text
            }
            return listOfNotNull(title, body, subText)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .joinToString("\n")
        }
}

/** What a notification appears to describe. */
enum class NotificationKind {
    PAYMENT_SUCCESS,
    PAYMENT_PENDING,
    PAYMENT_FAILED,
    REFUND_COMPLETED,
    REFUND_PENDING,
    INCOMING,
    REQUEST,
    CASHBACK,
    REMINDER,
    BALANCE,
    PROMOTIONAL,
    /** Contains OTP / PIN language - discarded immediately. */
    SENSITIVE,
    UNKNOWN,
}

/**
 * Parser output: everything that could be extracted. The [com.paisapulse.transaction.TransactionValidator]
 * decides whether (and how) it becomes a transaction.
 */
data class ParsedNotification(
    val sourcePackage: String,
    val sourceAppName: String,
    val kind: NotificationKind,
    val amountPaise: Long?,
    val merchant: String?,
    val transactionRef: String?,
    val bankRef: String?,
    val timestamp: Long,
    val confidence: Int,
    val notificationKey: String,
    /** True when an app-specific pattern (rather than the generic fallback) matched. */
    val appPatternMatched: Boolean,
)

interface TransactionParser {
    val packageName: String
    val appName: String
    fun parse(notification: RawNotification): ParsedNotification
}
