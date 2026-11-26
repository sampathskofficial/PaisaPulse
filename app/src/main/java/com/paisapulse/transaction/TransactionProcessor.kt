package com.paisapulse.transaction

import com.paisapulse.budget.DayWindow
import com.paisapulse.budget.TimeRange
import com.paisapulse.domain.model.Category
import com.paisapulse.domain.model.Transaction
import com.paisapulse.domain.model.TxStatus
import com.paisapulse.domain.model.TxType
import com.paisapulse.notification.BudgetEvent
import com.paisapulse.notification.BudgetNotifier
import com.paisapulse.notification.NotificationMessageBuilder
import com.paisapulse.parser.RawNotification
import com.paisapulse.parser.TransactionParserRegistry
import com.paisapulse.parser.UpiTextAnalyzer
import com.paisapulse.repository.TransactionRepository
import com.paisapulse.settings.SettingsRepository
import com.paisapulse.settings.UserSettings
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.ZoneId

sealed interface ProcessingOutcome {
    data class Filtered(val reason: FilterRejection) : ProcessingOutcome
    data object AlreadyProcessed : ProcessingOutcome
    data object NoParser : ProcessingOutcome
    data class Ignored(val reason: RejectReason) : ProcessingOutcome
    data class Recorded(val transaction: Transaction, val notified: Boolean) : ProcessingOutcome
    data class Duplicate(val existingId: Long, val reason: DuplicateReason) : ProcessingOutcome
    data class PossibleDuplicate(val newId: Long, val existingId: Long) : ProcessingOutcome
    data class Upgraded(val transactionId: Long, val notified: Boolean) : ProcessingOutcome
    data class MarkedFailed(val transactionId: Long) : ProcessingOutcome
    data class RefundRecorded(val transactionId: Long, val matchedOriginalId: Long?) : ProcessingOutcome
    data class Error(val message: String) : ProcessingOutcome
}

/**
 * The processing pipeline:
 * NotificationFilter -> ParserRegistry -> app parser -> Validator -> Dedup -> Repository ->
 * BudgetCalculator -> NotificationDispatcher. The UI observes the repository and updates itself.
 *
 * Processing is serialised with a mutex so two near-simultaneous notifications cannot both pass
 * the duplicate check.
 */
class TransactionProcessor(
    private val filter: NotificationFilter,
    private val registry: TransactionParserRegistry,
    private val validator: TransactionValidator,
    private val dedup: DeduplicationEngine,
    private val classifier: CategoryClassifier,
    private val refundMatcher: RefundMatcher,
    private val repository: TransactionRepository,
    private val settingsRepository: SettingsRepository,
    private val notifier: BudgetNotifier,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val zoneProvider: () -> ZoneId = { ZoneId.systemDefault() },
) {
    private val mutex = Mutex()

    /**
     * @param silent true for historical imports (inbox scan / catch-up): record but never notify.
     */
    suspend fun process(raw: RawNotification, silent: Boolean = false): ProcessingOutcome = mutex.withLock {
        try {
            processLocked(raw, silent)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            // Never include notification content in error messages.
            ProcessingOutcome.Error(t.javaClass.simpleName)
        }
    }

    private suspend fun processLocked(raw: RawNotification, silent: Boolean): ProcessingOutcome {
        val settings = settingsRepository.current().let { if (silent) it.copy(budgetNotificationsEnabled = false) else it }
        filter.check(raw, settings.detectionEnabled, settings.activeSources)?.let {
            return ProcessingOutcome.Filtered(it)
        }

        val notificationFp = Fingerprints.notification(raw)
        if (repository.isNotificationProcessed(notificationFp)) return ProcessingOutcome.AlreadyProcessed

        val parser = registry.parserFor(raw.packageName) ?: return ProcessingOutcome.NoParser
        val parsed = parser.parse(raw)
        repository.markNotificationProcessed(notificationFp, clock.millis())

        val validation = validator.validate(parsed)
        if (validation is ValidationResult.Rejected) {
            if (validation.reason == RejectReason.FAILED && parsed.amountPaise != null) {
                markMatchingPendingAsFailed(parsed.sourcePackage, parsed.amountPaise, parsed.merchant, parsed.transactionRef, parsed.timestamp, settings)
                    ?.let { return ProcessingOutcome.MarkedFailed(it) }
            }
            return ProcessingOutcome.Ignored(validation.reason)
        }
        validation as ValidationResult.Accepted

        val merchant = parsed.merchant ?: UNKNOWN_PAYEE
        val merchantKey = UpiTextAnalyzer.merchantKey(parsed.merchant)
        val category = if (validation.type == TxType.REFUND) Category.OTHER else
            (if (merchantKey.isNotEmpty()) repository.categoryRuleFor(merchantKey) else null)
                ?: classifier.classify(parsed.merchant)

        val candidate = Transaction(
            transactionRef = parsed.transactionRef,
            bankRef = parsed.bankRef,
            sourcePackage = parsed.sourcePackage,
            sourceAppName = parsed.sourceAppName,
            amountPaise = parsed.amountPaise!!,
            direction = validation.direction,
            status = validation.status,
            merchant = merchant,
            category = category,
            timestamp = parsed.timestamp,
            detectedAt = clock.millis(),
            confidence = parsed.confidence,
            type = validation.type,
            isManual = false,
            fingerprint = Fingerprints.transaction(
                parsed.sourcePackage, parsed.transactionRef, parsed.bankRef, parsed.amountPaise, parsed.merchant, parsed.timestamp,
            ),
            sourceNotificationKey = parsed.notificationKey,
        )

        if (candidate.type == TxType.REFUND) return handleRefund(candidate, settings)

        val windowMillis = settings.duplicateWindowSeconds.coerceAtLeast(10) * 1000L
        val nearby = repository.getBetween(TimeRange(candidate.timestamp - LOOKUP_MARGIN, candidate.timestamp + LOOKUP_MARGIN))
        val byRef = repository.findByReference(candidate.transactionRef, candidate.bankRef)
        val existing = (nearby + byRef).distinctBy { it.id }

        return when (val decision = dedup.evaluate(candidate, existing, windowMillis, CROSS_CHANNEL_WINDOW)) {
            is DedupDecision.Duplicate -> {
                val old = decision.existing
                when {
                    decision.reason == DuplicateReason.CROSS_CHANNEL -> pairChannels(old, candidate, settings)
                    canUpgrade(old, candidate) -> upgrade(old, candidate, settings)
                    else -> ProcessingOutcome.Duplicate(old.id, decision.reason)
                }
            }
            is DedupDecision.PossibleDuplicate -> {
                val old = decision.existing
                if (canUpgrade(old, candidate) && old.sourcePackage == candidate.sourcePackage &&
                    UpiTextAnalyzer.merchantKey(old.merchant) == merchantKey
                ) {
                    upgrade(old, candidate, settings)
                } else {
                    val id = repository.insert(candidate.copy(status = TxStatus.PENDING, matchedTransactionId = old.id))
                    ProcessingOutcome.PossibleDuplicate(id, old.id)
                }
            }
            DedupDecision.Unique -> {
                val id = repository.insert(candidate)
                val saved = candidate.copy(id = id)
                val notified = if (saved.isCountedExpense) notifyBudget(saved, settings) else false
                ProcessingOutcome.Recorded(saved, notified)
            }
        }
    }

    /**
     * Second channel (bank SMS / app) reported a payment we already have. Merge its references, record
     * the pairing, and confirm the payment if the first report was uncertain. Never counted twice.
     */
    private suspend fun pairChannels(old: Transaction, candidate: Transaction, settings: UserSettings): ProcessingOutcome {
        val confirmNow = old.status == TxStatus.PENDING && !old.isPossibleDuplicate && candidate.status == TxStatus.CONFIRMED
        val merged = old.copy(
            pairedSource = candidate.sourceAppName,
            transactionRef = old.transactionRef ?: candidate.transactionRef,
            bankRef = old.bankRef ?: candidate.bankRef,
            merchant = if (!old.userEdited && old.merchant == UNKNOWN_PAYEE && candidate.merchant != UNKNOWN_PAYEE) candidate.merchant else old.merchant,
            status = if (confirmNow) TxStatus.CONFIRMED else old.status,
            confidence = maxOf(old.confidence, candidate.confidence),
        )
        repository.update(merged)
        return if (confirmNow) ProcessingOutcome.Upgraded(old.id, notifyBudget(merged, settings))
        else ProcessingOutcome.Duplicate(old.id, DuplicateReason.CROSS_CHANNEL)
    }

    /** A PENDING payment (not a suspected duplicate) becomes CONFIRMED when its success arrives. */
    private fun canUpgrade(old: Transaction, candidate: Transaction) =
        old.status == TxStatus.PENDING && !old.isPossibleDuplicate && !old.isManual &&
            candidate.status == TxStatus.CONFIRMED && old.type == TxType.PAYMENT

    private suspend fun upgrade(old: Transaction, candidate: Transaction, settings: UserSettings): ProcessingOutcome {
        val upgraded = old.copy(
            status = TxStatus.CONFIRMED,
            confidence = maxOf(old.confidence, candidate.confidence),
            transactionRef = old.transactionRef ?: candidate.transactionRef,
            bankRef = old.bankRef ?: candidate.bankRef,
            merchant = if (old.userEdited) old.merchant else candidate.merchant,
            fingerprint = if (old.transactionRef == null && candidate.transactionRef != null) candidate.fingerprint else old.fingerprint,
        )
        repository.update(upgraded)
        return ProcessingOutcome.Upgraded(old.id, notifyBudget(upgraded, settings))
    }

    private suspend fun markMatchingPendingAsFailed(
        sourcePackage: String, amount: Long, merchant: String?, ref: String?, timestamp: Long, settings: UserSettings,
    ): Long? {
        val window = maxOf(settings.duplicateWindowSeconds * 1000L, FAILURE_MATCH_WINDOW)
        val key = UpiTextAnalyzer.merchantKey(merchant)
        val candidates = repository.getBetween(TimeRange(timestamp - window, timestamp + 1)) +
            repository.findByReference(ref, null)
        val match = candidates.firstOrNull {
            it.status == TxStatus.PENDING && it.type == TxType.PAYMENT && !it.isManual &&
                it.sourcePackage == sourcePackage && it.amountPaise == amount &&
                ((ref != null && it.transactionRef == ref) || key.isEmpty() || UpiTextAnalyzer.merchantKey(it.merchant) == key)
        } ?: return null
        repository.update(match.copy(status = TxStatus.FAILED))
        return match.id
    }

    private suspend fun handleRefund(refund: Transaction, settings: UserSettings): ProcessingOutcome {
        val existing = repository.findByReference(refund.transactionRef, refund.bankRef)
            .filter { it.type == TxType.REFUND }
        if (existing.isNotEmpty()) return ProcessingOutcome.Duplicate(existing.first().id, DuplicateReason.TRANSACTION_REF)

        val lookback = TimeRange(refund.timestamp - RefundMatcher.DEFAULT_LOOKBACK_MILLIS, refund.timestamp + 1)
        val payments = repository.getBetween(lookback) + repository.findByReference(refund.transactionRef, null)
        val paymentsDistinct = payments.distinctBy { it.id }
        val refundsSoFar = repository.getRefundsFor(paymentsDistinct.map { it.id })
            .groupBy { it.matchedTransactionId!! }.mapValues { (_, l) -> l.sumOf { it.amountPaise } }

        // Same-content refund notification for the same payee & amount within the window = duplicate.
        val windowMillis = settings.duplicateWindowSeconds * 1000L
        val sameRefund = paymentsDistinct.firstOrNull {
            it.type == TxType.REFUND && it.amountPaise == refund.amountPaise &&
                it.sourcePackage == refund.sourcePackage &&
                kotlin.math.abs(it.timestamp - refund.timestamp) <= windowMillis &&
                UpiTextAnalyzer.merchantKey(it.merchant) == UpiTextAnalyzer.merchantKey(refund.merchant)
        }
        if (sameRefund != null) return ProcessingOutcome.Duplicate(sameRefund.id, DuplicateReason.SIMILARITY)

        val original = refundMatcher.findOriginal(refund, paymentsDistinct, refundsSoFar)
        val toSave = if (original != null) {
            refund.copy(status = TxStatus.CONFIRMED, matchedTransactionId = original.id, category = original.category)
        } else {
            refund.copy(status = TxStatus.PENDING) // needs manual reconciliation
        }
        val id = repository.insert(toSave)
        return ProcessingOutcome.RefundRecorded(id, original?.id)
    }

    /** Sends a budget notification only for confirmed payments that fall in today's budget day. */
    private suspend fun notifyBudget(tx: Transaction, settings: UserSettings): Boolean {
        if (!settings.budgetNotificationsEnabled || !tx.isCountedExpense) return false
        val window = DayWindow(zoneProvider(), settings.dayStartHour.coerceIn(0, 23))
        val today = window.dateOf(clock.millis())
        if (window.dateOf(tx.timestamp) != today) return false
        val spentAfter = repository.netSpending(window.dayRange(today))
        val event = BudgetEvent(
            amountPaise = tx.amountPaise,
            merchant = tx.merchant.takeIf { it != UNKNOWN_PAYEE },
            spentBeforePaise = spentAfter - tx.amountPaise,
            spentAfterPaise = spentAfter,
            limitPaise = settings.dailyBudgetPaise,
            thresholds = settings.thresholds,
        )
        val message = NotificationMessageBuilder.build(event, settings.verbosity) ?: return false
        return notifier.notify(message, settings.showAmountsOnLockScreen)
    }

    companion object {
        const val UNKNOWN_PAYEE = "Unknown payee"
        /** Lookup margin for candidates around a new payment (the configurable window is applied inside). */
        private const val LOOKUP_MARGIN = 30L * 60 * 1000
        private const val FAILURE_MATCH_WINDOW = 30L * 60 * 1000
        private const val CROSS_CHANNEL_WINDOW = DeduplicationEngine.DEFAULT_CROSS_CHANNEL_WINDOW
    }
}
