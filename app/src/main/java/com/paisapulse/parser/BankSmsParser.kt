package com.paisapulse.parser

import com.paisapulse.core.money.AmountParser

/** Pseudo-package used for every bank-SMS transaction (SMS has no app package). */
object SmsSource {
    const val PACKAGE = "sms"
    const val NAME = "Bank SMS"

    /** Stable processing key for one SMS. */
    fun key(sender: String, timestamp: Long) = "sms|${sender.uppercase()}|$timestamp"
}

/**
 * Decides from the sender ID alone whether an SMS may be read. Indian commercial SMS use DLT
 * headers like "VM-HDFCBK" or "JD-SBIUPI-S". Personal numbers, promotional headers (-P) and
 * non-bank senders are rejected before the message body is touched.
 */
object BankSenderFilter {

    private val DLT = Regex("""^(?:[A-Z]{2}-)?([A-Z0-9]{5,9})(?:-([A-Z]))?$""")

    /** Header core -> display name. */
    private val KNOWN = mapOf(
        "HDFCBK" to "HDFC Bank", "HDFCBN" to "HDFC Bank", "HDFCCC" to "HDFC Bank",
        "SBIUPI" to "SBI", "SBIINB" to "SBI", "SBIPSG" to "SBI", "CBSSBI" to "SBI", "ATMSBI" to "SBI", "SBICRD" to "SBI Card", "SBMSMS" to "SBI",
        "ICICIB" to "ICICI Bank", "ICICIT" to "ICICI Bank", "ICICIO" to "ICICI Bank",
        "AXISBK" to "Axis Bank", "AXISBN" to "Axis Bank", "AXISCC" to "Axis Bank",
        "KOTAKB" to "Kotak Bank", "KOTAK" to "Kotak Bank", "KMBANK" to "Kotak Bank",
        "PNBSMS" to "PNB", "PNBBNK" to "PNB",
        "BOIIND" to "Bank of India", "BOBTXN" to "Bank of Baroda", "BOBSMS" to "Bank of Baroda", "BOBCRD" to "Bank of Baroda",
        "CANBNK" to "Canara Bank", "CNRBNK" to "Canara Bank",
        "UNIONB" to "Union Bank", "UBOIIN" to "Union Bank",
        "IDFCFB" to "IDFC FIRST Bank", "IDBIBK" to "IDBI Bank", "INDUSB" to "IndusInd Bank", "YESBNK" to "Yes Bank",
        "IOBCHN" to "Indian Overseas Bank", "IOBBNK" to "Indian Overseas Bank", "CENTBK" to "Central Bank", "INDBNK" to "Indian Bank",
        "UCOBNK" to "UCO Bank", "FEDBNK" to "Federal Bank", "SIBSMS" to "South Indian Bank", "KVBANK" to "Karur Vysya Bank",
        "KARBNK" to "Karnataka Bank", "CUBANK" to "City Union Bank", "RBLBNK" to "RBL Bank", "AUBANK" to "AU Bank",
        "BANDHN" to "Bandhan Bank", "DBSBNK" to "DBS Bank", "SCBANK" to "Standard Chartered", "HSBCIN" to "HSBC",
        "CITIBK" to "Citi", "AMEXIN" to "Amex", "JKBANK" to "J&K Bank", "PAYTMB" to "Paytm Payments Bank",
        "AIRBNK" to "Airtel Payments Bank", "FINOBK" to "Fino Bank", "IPPBNK" to "India Post Payments Bank",
        "EQUTAS" to "Equitas Bank", "UJJIVN" to "Ujjivan Bank", "ONECRD" to "OneCard",
    )

    private val BANKISH = Regex("""BNK|BANK|BK$""")

    /** @return bank display name if this sender is an accepted bank, else null. */
    fun bankName(sender: String?): String? {
        val s = sender?.trim()?.uppercase() ?: return null
        if (s.any { it.isWhitespace() } || s.startsWith("+") || s.all { it.isDigit() }) return null
        val m = DLT.matchEntire(s) ?: return null
        if (m.groupValues[2] == "P") return null // promotional
        val core = m.groupValues[1]
        if (core.all { it.isDigit() }) return null
        KNOWN[core]?.let { return it }
        return if (BANKISH.containsMatchIn(core)) "Bank ($core)" else null
    }

    fun isBank(sender: String?): Boolean = bankName(sender) != null
}

/**
 * Parses Indian bank debit / credit SMS. Bank formats differ widely, so this uses a small set of
 * ordered rules (see BankSmsParserTest for the supported shapes) and falls back conservatively.
 */
class BankSmsParser : TransactionParser {
    override val packageName = SmsSource.PACKAGE
    override val appName = SmsSource.NAME

    private fun rx(vararg p: String) = p.map { Regex(it, RegexOption.IGNORE_CASE) }
    private fun List<Regex>.anyIn(t: String) = any { it.containsMatchIn(t) }

    private val SENSITIVE = rx("""\botp\b""", """one[\s-]time password""", """\bverification code\b""", """\bcvv\b""", """\bupi\s*pin\b""", """\bm-?pin\b""")
    private val FUTURE = rx(
        """will be debited""", """to be debited""", """\bis due\b""", """\bdue (?:on|by|date)\b""", """\bmandate\b""",
        """\bscheduled\b""", """\bauto-?pay\b.{0,40}\bon\b""", """\bpresent(?:ed|ation)\b""", """\breminder\b""",
    )
    private val FAILED = rx("""\bfailed\b""", """\bdeclined\b""", """\bunsuccessful\b""", """\brejected\b""", """\bnot (?:been )?processed\b""")
    private val REFUND = rx("""\brefund""", """\breversed\b""", """\breversal\b""", """credited back""")
    private val DEBIT = rx(
        """\bdebited\b""", """\bspent\b""", """\bsent\b""", """\bwithdrawn\b""", """\bwithdrawal\b""", """\bpaid\b""",
        """\bpurchase\b""", """\btxn of\b""", """\bdebit of\b""", """\btransferred\b""", """\bdr\.?\s*(?:₹|rs|inr)""",
    )
    private val CREDIT = rx("""\bcredited\b""", """\breceived\b""", """\bdeposited\b""", """\bcr\.?\s*(?:₹|rs|inr)""")
    private val BALANCE = rx("""\bbal(?:ance)?\b""", """\bavl\b""")

    private val NUM = """(?<amount>\d[\d,]*(?:\.\d{1,2})?)"""
    private val CUR = """(?:₹|\brs\.?|\binr)"""
    private val AMOUNT_NEAR_DEBIT = rx(
        """\b(?:debited|spent|sent|withdrawn|paid|transferred)\s+(?:by|for|of|with)?\s*$CUR?\s*$NUM(?!\d)""",
        """$CUR\s*$NUM(?!\d)\s*(?:has been\s+|is\s+|was\s+)?(?:debited|spent|sent|withdrawn|paid|transferred)""",
        """\b(?:txn|debit|purchase|payment|transaction)\s+of\s+$CUR\s*$NUM(?!\d)""",
    )
    private val AMOUNT_NEAR_CREDIT = rx(
        """\b(?:credited|refunded|reversed)\s+(?:by|for|of|with)?\s*$CUR?\s*$NUM(?!\d)""",
        """$CUR\s*$NUM(?!\d)\s*(?:has been\s+|is\s+|was\s+)?(?:credited|refunded|reversed)""",
    )

    private val NAME = """(?<m>[A-Za-z0-9][A-Za-z0-9@&.'_\- ]{1,40}?)"""
    private val NAME_END = """(?=\s*(?:\bon\b|\bref\b|\brefno\b|\bupi\b|\bvia\b|\bavl\b|\bbal\b|\bnot you\b|\bif not\b|\bcall\b|\bdt\b|\bdate\b|[.;,(\n]|$))"""
    private val MERCHANT = rx(
        """UPI/P2[AMP]/\d{6,}/(?<m>[^/\n]{2,40})""",
        """\btrf to\s+$NAME$NAME_END""",
        """;\s*$NAME\s+credited\b""",
        """\b(?:to|towards)\s+(?:vpa\s+)?$NAME$NAME_END""",
        """\bat\s+$NAME$NAME_END""",
        """\binfo:?\s*$NAME$NAME_END""",
    )
    private val REFUND_FROM = rx("""\b(?:from|by)\s+$NAME$NAME_END""")

    private val REF = Regex("""\b(?:upi\s*ref(?:erence)?(?:\s*no)?|ref(?:erence)?\s*no|refno|ref|upi|utr|rrn|imps ref)\b[\s.:#-]*(?<r>\d{12})(?!\d)""", RegexOption.IGNORE_CASE)
    private val BARE_REF = Regex("""(?<![\d.,])\d{12}(?![\d.,])""")

    override fun parse(notification: RawNotification): ParsedNotification {
        val sender = notification.title
        val bank = BankSenderFilter.bankName(sender) ?: SmsSource.NAME
        val text = AmountParser.normalizeCurrency(notification.text.orEmpty()).replace(Regex("""[ \t]+"""), " ").trim()

        val kind = classify(text)
        val amount = when (kind) {
            NotificationKind.PAYMENT_SUCCESS -> firstAmount(AMOUNT_NEAR_DEBIT, text) ?: fallbackAmount(text)
            NotificationKind.REFUND_COMPLETED, NotificationKind.INCOMING -> firstAmount(AMOUNT_NEAR_CREDIT, text) ?: fallbackAmount(text)
            else -> firstAmount(AMOUNT_NEAR_DEBIT, text) ?: fallbackAmount(text)
        }
        val merchant = when (kind) {
            NotificationKind.REFUND_COMPLETED -> firstName(REFUND_FROM, text) ?: firstName(MERCHANT, text)
            else -> firstName(MERCHANT, text)
        }
        val ref = REF.find(text)?.groups?.get("r")?.value ?: BARE_REF.find(text)?.value

        var confidence = 0
        if (amount != null) confidence += 40
        if (kind == NotificationKind.PAYMENT_SUCCESS || kind == NotificationKind.REFUND_COMPLETED) confidence += 30
        if (ref != null) confidence += 15
        if (merchant != null) confidence += 10
        if (!bank.startsWith("Bank")) confidence += 5

        return ParsedNotification(
            sourcePackage = SmsSource.PACKAGE,
            sourceAppName = "$bank SMS",
            kind = kind,
            amountPaise = amount,
            merchant = merchant,
            transactionRef = ref,
            bankRef = null,
            timestamp = notification.postedAt,
            confidence = confidence.coerceIn(0, 100),
            notificationKey = notification.key,
            appPatternMatched = true,
        )
    }

    fun classify(text: String): NotificationKind {
        if (SENSITIVE.anyIn(text)) return NotificationKind.SENSITIVE
        if (FUTURE.anyIn(text)) return NotificationKind.REMINDER
        val debit = DEBIT.anyIn(text)
        val credit = CREDIT.anyIn(text)
        return when {
            FAILED.anyIn(text) -> NotificationKind.PAYMENT_FAILED
            REFUND.anyIn(text) && credit -> NotificationKind.REFUND_COMPLETED
            debit && firstAmount(AMOUNT_NEAR_DEBIT, text) != null -> NotificationKind.PAYMENT_SUCCESS
            credit -> NotificationKind.INCOMING
            debit -> NotificationKind.PAYMENT_SUCCESS
            BALANCE.anyIn(text) -> NotificationKind.BALANCE
            else -> NotificationKind.UNKNOWN
        }
    }

    private fun firstAmount(patterns: List<Regex>, text: String): Long? {
        for (r in patterns) {
            val v = r.find(text)?.groups?.get("amount")?.value ?: continue
            AmountParser.parseNumber(v)?.let { return it }
        }
        return null
    }

    /** First currency amount that is not a balance / limit figure. */
    private fun fallbackAmount(text: String): Long? {
        val r = Regex(AmountParser.AMOUNT_PATTERN, RegexOption.IGNORE_CASE)
        for (m in r.findAll(text)) {
            val before = text.substring(maxOf(0, m.range.first - 18), m.range.first).lowercase()
            if (before.contains("bal") || before.contains("limit") || before.contains("avl")) continue
            m.groups["amount"]?.value?.let(AmountParser::parseNumber)?.let { return it }
        }
        return null
    }

    private fun firstName(patterns: List<Regex>, text: String): String? {
        for (r in patterns) {
            for (m in r.findAll(text)) {
                val raw = m.groups["m"]?.value ?: continue
                val cleaned = UpiTextAnalyzer.cleanMerchant(raw) ?: continue
                val lower = cleaned.lowercase()
                if (lower.startsWith("a/c") || lower.startsWith("ac ") || lower.startsWith("acct") || lower.startsWith("account") ||
                    lower.startsWith("your") || lower.matches(Regex("""x+\d+|\*+\d+|\d+"""))
                ) continue
                return cleaned
            }
        }
        return null
    }
}
