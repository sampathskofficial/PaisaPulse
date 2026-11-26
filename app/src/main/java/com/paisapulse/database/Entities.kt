package com.paisapulse.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Enum-like columns are stored as their String names so that reordering enums never corrupts data.
 * Money is stored as INTEGER paise.
 */
@Entity(
    tableName = "transactions",
    indices = [
        Index("timestamp"),
        Index("transactionRef"),
        Index("bankRef"),
        Index("fingerprint"),
        Index("sourcePackage"),
        Index("category"),
        Index("matchedTransactionId"),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val transactionRef: String?,
    val bankRef: String?,
    val sourcePackage: String,
    val sourceAppName: String,
    val amountPaise: Long,
    val direction: String,
    val status: String,
    val merchant: String,
    val category: String,
    val timestamp: Long,
    val detectedAt: Long,
    val confidence: Int,
    val type: String,
    val isManual: Boolean,
    val fingerprint: String?,
    val matchedTransactionId: Long?,
    val userEdited: Boolean,
    val note: String?,
    val sourceNotificationKey: String?,
    /** Added in schema v2. */
    val pairedSource: String? = null,
)

/** Hash of a processed notification rendering. Contains no notification text. */
@Entity(tableName = "processed_notifications")
data class ProcessedNotificationEntity(
    @PrimaryKey val fingerprint: String,
    @ColumnInfo(index = true) val processedAt: Long,
)

/** User-taught category for a merchant key. */
@Entity(tableName = "merchant_rules")
data class MerchantRuleEntity(
    @PrimaryKey val merchantKey: String,
    val category: String,
    val updatedAt: Long,
)
