package com.paisapulse.testutil

import com.paisapulse.budget.TimeRange
import com.paisapulse.domain.model.Category
import com.paisapulse.domain.model.Transaction
import com.paisapulse.domain.model.TxDirection
import com.paisapulse.domain.model.TxStatus
import com.paisapulse.domain.model.TxType
import com.paisapulse.notification.BudgetMessage
import com.paisapulse.notification.BudgetNotifier
import com.paisapulse.repository.TransactionFilter
import com.paisapulse.repository.TransactionRepository
import com.paisapulse.settings.SettingsRepository
import com.paisapulse.settings.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class InMemoryTransactionRepository : TransactionRepository {
    private val rows = MutableStateFlow<List<Transaction>>(emptyList())
    private val processed = mutableMapOf<String, Long>()
    private val rules = mutableMapOf<String, Category>()
    private var nextId = 1L

    val all: List<Transaction> get() = rows.value.sortedBy { it.id }

    override fun observeAll(): Flow<List<Transaction>> = rows.map { it.sortedByDescending { t -> t.timestamp } }
    override fun observeFiltered(filter: TransactionFilter): Flow<List<Transaction>> = rows.map { list ->
        list.filter { t ->
            (filter.range == null || t.timestamp in filter.range) &&
                (filter.category == null || t.category == filter.category) &&
                (filter.sourcePackage == null || t.sourcePackage == filter.sourcePackage) &&
                (filter.query == null || t.merchant.contains(filter.query, ignoreCase = true))
        }
    }
    override fun observeBetween(range: TimeRange) = rows.map { l -> l.filter { it.timestamp in range } }
    override fun observeById(id: Long) = rows.map { l -> l.firstOrNull { it.id == id } }
    override fun observeRecent(limit: Int) = rows.map { l -> l.sortedByDescending { it.timestamp }.take(limit) }
    override fun observePendingCount() = rows.map { l -> l.count { it.status == TxStatus.PENDING } }
    override fun observeMatchedRefunds() = rows.map { l -> l.filter { it.type == TxType.REFUND && it.status == TxStatus.CONFIRMED && it.matchedTransactionId != null } }

    override suspend fun insert(tx: Transaction): Long {
        val id = nextId++
        rows.value = rows.value + tx.copy(id = id)
        return id
    }
    override suspend fun update(tx: Transaction) { rows.value = rows.value.map { if (it.id == tx.id) tx else it } }
    override suspend fun delete(id: Long) {
        rows.value = rows.value.filter { it.id != id }.map {
            if (it.matchedTransactionId == id) it.copy(matchedTransactionId = null) else it
        }
    }
    override suspend fun deleteAll() { rows.value = emptyList(); processed.clear(); rules.clear() }
    override suspend fun getById(id: Long) = rows.value.firstOrNull { it.id == id }
    override suspend fun getBetween(range: TimeRange) = rows.value.filter { it.timestamp in range }
    override suspend fun findByReference(transactionRef: String?, bankRef: String?) = rows.value.filter {
        (transactionRef != null && it.transactionRef == transactionRef) || (bankRef != null && it.bankRef == bankRef)
    }
    override suspend fun getRefundsFor(paymentIds: List<Long>) = rows.value.filter {
        it.type == TxType.REFUND && it.status == TxStatus.CONFIRMED && it.matchedTransactionId in paymentIds
    }
    override suspend fun isNotificationProcessed(fingerprint: String) = fingerprint in processed
    override suspend fun markNotificationProcessed(fingerprint: String, at: Long) { processed[fingerprint] = at }
    override suspend fun pruneProcessedNotifications(olderThan: Long) { processed.entries.removeIf { it.value < olderThan } }
    override suspend fun categoryRuleFor(merchantKey: String) = rules[merchantKey]
    override suspend fun setCategoryRule(merchantKey: String, category: Category) { rules[merchantKey] = category }
}

class FakeSettingsRepository(initial: UserSettings = UserSettings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    override val settings: Flow<UserSettings> = state
    override suspend fun current() = state.value
    override suspend fun update(transform: (UserSettings) -> UserSettings) { state.value = transform(state.value) }
    override suspend fun reset() { state.value = UserSettings() }
}

/** Records messages; [permissionGranted] = false simulates a denied POST_NOTIFICATIONS permission. */
class RecordingNotifier(var permissionGranted: Boolean = true) : BudgetNotifier {
    val posted = mutableListOf<BudgetMessage>()
    var suppressed = 0
    override fun notify(message: BudgetMessage, showAmountsOnLockScreen: Boolean): Boolean {
        if (!permissionGranted) { suppressed++; return false }
        posted += message
        return true
    }
}

fun tx(
    id: Long = 0,
    amountRupees: Long,
    timestamp: Long,
    merchant: String = "Shop",
    status: TxStatus = TxStatus.CONFIRMED,
    type: TxType = TxType.PAYMENT,
    source: String = "com.phonepe.app",
    ref: String? = null,
    matched: Long? = null,
    category: Category = Category.OTHER,
    notificationKey: String? = null,
    manual: Boolean = false,
) = Transaction(
    id = id,
    transactionRef = ref,
    sourcePackage = source,
    sourceAppName = "Test",
    amountPaise = amountRupees * 100,
    direction = if (type == TxType.REFUND) TxDirection.INCOMING else TxDirection.OUTGOING,
    status = status,
    merchant = merchant,
    category = category,
    timestamp = timestamp,
    detectedAt = timestamp,
    confidence = 90,
    type = type,
    isManual = manual,
    matchedTransactionId = matched,
    sourceNotificationKey = notificationKey,
)
