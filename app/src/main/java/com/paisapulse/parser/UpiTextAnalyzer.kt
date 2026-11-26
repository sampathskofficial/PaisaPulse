package com.paisapulse.parser

import com.paisapulse.core.money.AmountParser

/**
 * Shared, app-agnostic text analysis used by every parser strategy:
 * classification, amount / merchant / reference extraction.
 *
 * Rules are deliberately small and ordered rather than one giant regex, so each one can be
 * reasoned about and unit-tested. Notification formats are NOT guaranteed by the payment apps
 * and may change at any time.
 */
object UpiTextAnalyzer {

    private fun rx(vararg patterns: String) = patterns.map { Regex(it, RegexOption.IGNORE_CASE) }
    private fun List<Regex>.anyIn(text: String) = any { it.containsMatchIn(text) }

    const val AMOUNT = AmountParser.AMOUNT_PATTERN
    /** Merchant / payee name: letters, digits, common punctuation, VPAs. Lazy so it stops at [MERCHANT_END]. */
    const val MERCHANT = """(?<merchant>[\p{L}\p{N}][\p{L}\p{N}&.'@_\- ]{0,48}?)"""
    const val MERCHANT_END =
        """(?=\s*(?:\b(?:on|via|using|for|from|ref|upi|txn|is|was|has|have|at|with|successfully|through|and|failed|declined|pending|cancell?ed|successful|reversed|refunded|completed?|done)\b|[,!|\n(·:;]|\.(?:\s|$)|$))"""

    private val SENSITIVE = rx("""\botp\b""", """\bupi\s*pin\b""", """\bm-?pin\b""", """one[\s-]time password""", """\bcvv\b""")

    private val REFUND_COMPLETED = rx(
        """(?<!will be )(?<!would be )(?<!to be )\brefunded\b""",
        """\brefund\b(?:(?!will|would|to be|shall).){0,40}?\b(?:credited|processed|successful|completed|received)\b""",
        """(?<!will be )\breversed\b""",
        """credited back""",
    )
    private val REFUND_MENTION = rx("""\brefund""")

    private val FAILED = rx(
        """\bfailed\b""", """\bdeclined\b""", """\bunsuccessful\b""", """\bnot successful\b""",
        """could not be (?:completed|processed)""", """\bcancell?ed\b""", """\brejected\b""", """\bexpired\b""",
    )

    private val REQUEST = rx(
        """\brequested\b""", """\brequesting\b""", """collect request""", """payment request""",
        """\brequest (?:for|of)\b""", """sent you a request""", """\bwants\s+(?:₹|rs|inr)""",
    )

    private val CASHBACK = rx("""cashback""", """scratch\s?card""", """\brewards?\b""", """\byou(?:'ve| have)? won\b""")

    private val INCOMING = rx(
        """\breceived\b.{0,60}?\bfrom\b""", """\bpaid you\b""", """\bsent you\b""",
        """credited (?:to|in|into) your""", """added to your""", """money received""",
        """\byou(?:'ve| have)? received\b""",
    )

    private val OUTGOING_CONFIRMED = rx(
        """\byou(?:'ve| have)? paid\b""",
        """\bpaid\s+to\b""",
        """\bpaid\s*(?:₹|rs\.?|inr)""",
        """\bpaid successfully\b""",
        """\bsuccessfully (?:paid|sent|transferred)\b""",
        """\bsent\s*(?:₹|rs\.?|inr)""",
        """\bsent\s+to\b""",
        """\byou(?:'ve| have)? sent\b""",
        """\bmoney sent\b""",
        """\btransferred\s+(?:to\b|(?:₹|rs\.?|inr))""",
        """\bdebited\b""",
        """\b(?:payment|transaction|transfer)\b.{0,80}?\b(?:is |was |has been )?successful\b""",
        """\bpayment (?:done|completed?)\b""",
        """(?:₹|rs\.?|inr)\s*[\d,]+(?:\.\d{1,2})?\s+paid\b""",
    )

    private val PENDING = rx(
        """\bpending\b""", """\bprocessing\b""", """\bin progress\b""", """\bawaiting\b""",
        """\bunder process\b""", """\binitiated\b""", """\bbeing processed\b""",
    )
    private val OUTGOING_INTENT = rx("""\bpayment (?:of|to)\b""", """\bpaying\b""", """\bsending\b""", """\btransfer (?:of|to)\b""")

    private val REMINDER = rx(
        """\breminder\b""", """\bdue\b""", """\bpay now\b""", """\bbill (?:is )?(?:due|generated)\b""",
        """don'?t forget""", """\bautopay\b.{0,30}\bscheduled\b""",
    )
    private val BALANCE = rx("""\bbalance\b""", """\bavl\.? bal""", """\bbal(?:ance)? enquiry""")
    private val PROMOTIONAL = rx(
        """\boffers?\b""", """\d+\s*% off""", """\bdiscount""", """\bget up to\b""", """limited time""",
        """\binvite\b""", """\brefer\b""", """\bdeals?\b""", """\bsale\b""", """\bcoupon""",
    )

    /** Classifies normalised notification text. Order matters; see unit tests for the contract. */
    fun classify(text: String): NotificationKind {
        if (SENSITIVE.anyIn(text)) return NotificationKind.SENSITIVE
        val confirmed = OUTGOING_CONFIRMED.anyIn(text)
        val pending = PENDING.anyIn(text)
        return when {
            REFUND_COMPLETED.anyIn(text) -> NotificationKind.REFUND_COMPLETED
            FAILED.anyIn(text) -> NotificationKind.PAYMENT_FAILED
            REFUND_MENTION.anyIn(text) -> NotificationKind.REFUND_PENDING
            REQUEST.anyIn(text) && !confirmed -> NotificationKind.REQUEST
            CASHBACK.anyIn(text) && !confirmed -> NotificationKind.CASHBACK
            INCOMING.anyIn(text) -> NotificationKind.INCOMING
            confirmed && pending -> NotificationKind.PAYMENT_PENDING
            confirmed -> NotificationKind.PAYMENT_SUCCESS
            REMINDER.anyIn(text) -> NotificationKind.REMINDER
            pending && OUTGOING_INTENT.anyIn(text) -> NotificationKind.PAYMENT_PENDING
            BALANCE.anyIn(text) -> NotificationKind.BALANCE
            PROMOTIONAL.anyIn(text) -> NotificationKind.PROMOTIONAL
            else -> NotificationKind.UNKNOWN
        }
    }

    /** Generic "amount + payee" patterns used when no app-specific pattern matches. */
    val GENERIC_PATTERNS: List<Regex> = rx(
        """\b(?:you(?:'ve| have)?\s+)?(?:paid|sent|transferred)\s+$AMOUNT\s+(?:successfully\s+)?to\s+$MERCHANT$MERCHANT_END""",
        """$AMOUNT\s+(?:paid|sent|transferred|debited)\s+(?:successfully\s+)?to\s+$MERCHANT$MERCHANT_END""",
        """\b(?:payment|transaction|transfer)\s+of\s+$AMOUNT\s+to\s+$MERCHANT$MERCHANT_END""",
    )

    private val PAYEE_ONLY = rx(
        """\b(?:paid|sent|transferred|payment)\s+(?:successfully\s+)?to\s+$MERCHANT$MERCHANT_END""",
        """\bto\s+$MERCHANT$MERCHANT_END""",
    )

    private val REFUND_SOURCE = rx("""\b(?:from|by)\s+$MERCHANT$MERCHANT_END""")

    /** Refund notifications name the payee as "from X" / "by X". */
    fun extractRefundSource(text: String): String? {
        for (regex in REFUND_SOURCE) {
            for (m in regex.findAll(text)) {
                cleanMerchant(m.groups["merchant"]?.value)?.let { return it }
            }
        }
        return null
    }

    /** Extracts the most likely payment amount: first amount found. */
    fun extractAmount(text: String): Long? = AmountParser.extractFirst(text)

    fun extractMerchant(text: String): String? {
        for (regex in PAYEE_ONLY) {
            val m = regex.find(text) ?: continue
            cleanMerchant(m.groups["merchant"]?.value)?.let { return it }
        }
        return null
    }

    private val REF_PATTERNS = listOf(
        // UPI reference / UTR / RRN -> transaction ref
        RefPattern(isBank = false, regex = Regex("""\b(?:upi\s*(?:ref(?:erence)?|txn|transaction)?\.?\s*(?:no|id|number)?|utr(?:\s*no)?|rrn)\b[\s.:#-]*(?<ref>[A-Za-z0-9]{8,35})""", RegexOption.IGNORE_CASE)),
        RefPattern(isBank = true, regex = Regex("""\bbank\s*ref(?:erence)?\.?\s*(?:no|id|number)?\b[\s.:#-]*(?<ref>[A-Za-z0-9]{6,35})""", RegexOption.IGNORE_CASE)),
        RefPattern(isBank = false, regex = Regex("""\b(?:txn|transaction)\s*(?:id|no|ref)\b[\s.:#-]*(?<ref>[A-Za-z0-9]{8,35})""", RegexOption.IGNORE_CASE)),
        RefPattern(isBank = false, regex = Regex("""\bref(?:erence)?\.?\s*(?:no|id|number)?\b[\s.:#-]*(?<ref>[A-Za-z0-9]{8,35})""", RegexOption.IGNORE_CASE)),
    )

    private data class RefPattern(val isBank: Boolean, val regex: Regex)

    /** Returns (transactionRef, bankRef). References must contain at least 6 digits to count. */
    fun extractReferences(text: String): Pair<String?, String?> {
        var txRef: String? = null
        var bankRef: String? = null
        for (p in REF_PATTERNS) {
            val value = p.regex.find(text)?.groups?.get("ref")?.value ?: continue
            if (value.count { it.isDigit() } < 6) continue
            if (p.isBank) {
                if (bankRef == null) bankRef = value.uppercase()
            } else if (txRef == null) {
                txRef = value.uppercase()
            }
        }
        if (txRef != null && txRef == bankRef) txRef = null
        if (txRef == null) {
            // A bare 12-digit number is the standard UPI RRN format.
            txRef = Regex("""(?<![\d.,])\d{12}(?![\d.,])""").find(text)?.value?.takeIf { it != bankRef }
        }
        return txRef to bankRef
    }

    private val GENERIC_TITLES = rx(
        """^payment""", """^transaction""", """^money""", """successful""", """^paid""", """^sent""",
        """^received""", """^upi""", """^alert""", """^update""", """^you""", """^your""",
    )

    /** Heuristic: some apps put the payee name alone in the title. */
    fun merchantFromTitle(title: String?, appName: String): String? {
        val t = title?.trim().orEmpty()
        if (t.isEmpty() || t.length > 40) return null
        if (t.any { it.isDigit() } || t.contains('₹')) return null
        if (t.equals(appName, ignoreCase = true)) return null
        if (GENERIC_TITLES.anyIn(t)) return null
        return cleanMerchant(t)
    }

    private val TRAILING_NOISE = Regex("""[\s.\-_,:;]+$""")

    fun cleanMerchant(raw: String?): String? {
        if (raw == null) return null
        val cleaned = raw.replace(Regex("""\s+"""), " ").trim().replace(TRAILING_NOISE, "")
        if (cleaned.length < 2) return null
        val lower = cleaned.lowercase()
        if (lower in setOf("you", "your", "your account", "your bank", "your bank account", "account", "bank", "the")) return null
        return cleaned.take(48)
    }

    /** Normalises a merchant name into a comparison key ("Swiggy Ltd." -> "swiggyltd"). */
    fun merchantKey(merchant: String?): String =
        merchant.orEmpty().lowercase().substringBefore('@').filter { it.isLetterOrDigit() }

    /** Collapses whitespace and normalises currency glyphs. */
    fun normalize(text: String): String =
        AmountParser.normalizeCurrency(text).replace(Regex("""[ \t]+"""), " ").trim()
}
