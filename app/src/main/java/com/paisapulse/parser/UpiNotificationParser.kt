package com.paisapulse.parser

/**
 * Base strategy shared by app parsers. Subclasses contribute [appPatterns] - regexes with
 * named groups `amount` and (optionally) `merchant` that describe how that particular app
 * phrases a successful outgoing payment. When none match, the generic analyzer is used and
 * confidence is lower.
 */
abstract class UpiNotificationParser : TransactionParser {

    protected open val appPatterns: List<Regex> = emptyList()

    protected fun pattern(p: String) = Regex(p, RegexOption.IGNORE_CASE)

    override fun parse(notification: RawNotification): ParsedNotification {
        val text = UpiTextAnalyzer.normalize(notification.combinedText)
        val kind = UpiTextAnalyzer.classify(text)

        var amount: Long? = null
        var merchant: String? = null
        var appMatched = false

        if (kind == NotificationKind.PAYMENT_SUCCESS || kind == NotificationKind.PAYMENT_PENDING) {
            for (regex in appPatterns) {
                val m = regex.find(text) ?: continue
                val a = m.groups["amount"]?.value?.let(com.paisapulse.core.money.AmountParser::parseNumber) ?: continue
                amount = a
                merchant = runCatching { m.groups["merchant"]?.value }.getOrNull()?.let(UpiTextAnalyzer::cleanMerchant)
                appMatched = true
                break
            }
            if (amount == null) {
                for (regex in UpiTextAnalyzer.GENERIC_PATTERNS) {
                    val m = regex.find(text) ?: continue
                    val a = m.groups["amount"]?.value?.let(com.paisapulse.core.money.AmountParser::parseNumber) ?: continue
                    amount = a
                    merchant = UpiTextAnalyzer.cleanMerchant(m.groups["merchant"]?.value)
                    break
                }
            }
        }
        if (amount == null) amount = UpiTextAnalyzer.extractAmount(text)
        if (merchant == null && kind == NotificationKind.REFUND_COMPLETED) merchant = UpiTextAnalyzer.extractRefundSource(text)
        if (merchant == null) merchant = UpiTextAnalyzer.extractMerchant(text)
        if (merchant == null) merchant = UpiTextAnalyzer.merchantFromTitle(notification.title, appName)

        val (txRef, bankRef) = UpiTextAnalyzer.extractReferences(text)

        return ParsedNotification(
            sourcePackage = packageName,
            sourceAppName = appName,
            kind = kind,
            amountPaise = amount,
            merchant = merchant,
            transactionRef = txRef,
            bankRef = bankRef,
            timestamp = notification.postedAt,
            confidence = confidence(kind, amount, merchant, txRef ?: bankRef, appMatched),
            notificationKey = notification.key,
            appPatternMatched = appMatched,
        )
    }

    private fun confidence(kind: NotificationKind, amount: Long?, merchant: String?, ref: String?, appMatched: Boolean): Int {
        var c = 0
        if (amount != null) c += 35
        c += when (kind) {
            NotificationKind.PAYMENT_SUCCESS, NotificationKind.REFUND_COMPLETED -> 25
            NotificationKind.PAYMENT_PENDING -> 10
            else -> 0
        }
        if (appMatched) c += 20
        if (ref != null) c += 10
        if (merchant != null) c += 10
        return c.coerceIn(0, 100)
    }

    companion object {
        const val A = UpiTextAnalyzer.AMOUNT
        const val M = UpiTextAnalyzer.MERCHANT
        const val END = UpiTextAnalyzer.MERCHANT_END
    }
}
