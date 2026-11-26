package com.paisapulse.notification

import com.paisapulse.budget.BudgetCalculator
import com.paisapulse.budget.BudgetLevel
import com.paisapulse.budget.BudgetThresholds
import com.paisapulse.core.money.Money
import com.paisapulse.settings.NotificationVerbosity

/** Input for a budget notification after a confirmed outgoing payment. */
data class BudgetEvent(
    val amountPaise: Long,
    val merchant: String?,
    val spentBeforePaise: Long,
    val spentAfterPaise: Long,
    val limitPaise: Long,
    val thresholds: BudgetThresholds,
)

enum class MessageChannel { UPDATES, ALERTS }

data class BudgetMessage(
    val channel: MessageChannel,
    val title: String,
    val body: String,
    /** Redacted version for the lock screen. */
    val publicTitle: String,
    val publicBody: String,
)

/** Pure text generation - no Android dependencies - so wording is unit-testable. */
object NotificationMessageBuilder {

    fun build(event: BudgetEvent, verbosity: NotificationVerbosity): BudgetMessage? {
        val before = BudgetCalculator.levelFor(event.limitPaise, event.spentBeforePaise, event.thresholds)
        val after = BudgetCalculator.summarize(event.limitPaise, event.spentAfterPaise, event.thresholds)
        val limit = Money.format(event.limitPaise)
        val spent = Money.format(event.spentAfterPaise)

        // Threshold crossings are alerts and are sent at every verbosity level.
        if (after.level == BudgetLevel.EXCEEDED && before != BudgetLevel.EXCEEDED) {
            return BudgetMessage(
                channel = MessageChannel.ALERTS,
                title = "Daily budget exceeded",
                body = "You spent $spent against a $limit budget.",
                publicTitle = "Daily budget exceeded",
                publicBody = "Unlock to see details",
            )
        }
        if (after.level == BudgetLevel.WARNING && before.ordinal < BudgetLevel.WARNING.ordinal) {
            return BudgetMessage(
                channel = MessageChannel.ALERTS,
                title = "You have used ${after.percentUsed}% of today's budget.",
                body = "${Money.format(after.remainingPaise)} remaining.",
                publicTitle = "Budget alert",
                publicBody = "Unlock to see details",
            )
        }

        val statusLine = if (after.isExceeded) {
            "Over budget by ${Money.format(after.overspentPaise)}."
        } else {
            "${Money.format(after.remainingPaise)} remaining today."
        }
        val amount = Money.format(event.amountPaise)
        return when (verbosity) {
            NotificationVerbosity.ALERTS_ONLY -> null
            NotificationVerbosity.COMPACT -> BudgetMessage(
                channel = MessageChannel.UPDATES,
                title = if (after.isExceeded) "Over budget by ${Money.format(after.overspentPaise)}"
                else "${Money.format(after.remainingPaise)} left today",
                body = "Payment of $amount recorded.",
                publicTitle = "Spending updated",
                publicBody = "Unlock to see details",
            )
            NotificationVerbosity.DETAILED -> BudgetMessage(
                channel = MessageChannel.UPDATES,
                title = "Payment detected: $amount" + (event.merchant?.let { " · $it" } ?: ""),
                body = "Spent today: $spent / $limit\n$statusLine",
                publicTitle = "Spending updated",
                publicBody = "Unlock to see details",
            )
        }
    }
}
