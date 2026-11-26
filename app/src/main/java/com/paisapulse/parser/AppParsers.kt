package com.paisapulse.parser

/*
 * App-specific parsing strategies.
 *
 * IMPORTANT: The phrasings below are best-effort assumptions based on commonly seen notification
 * wording. Payment apps do not publish or guarantee notification formats; they change with app
 * updates, language settings and A/B tests. Each parser therefore falls back to the generic
 * analyzer, and low-confidence results are stored as PENDING rather than counted.
 */

class GooglePayParser : UpiNotificationParser() {
    override val packageName = SupportedApps.GOOGLE_PAY
    override val appName = "Google Pay"
    override val appPatterns = listOf(
        pattern("""\byou(?:'ve| have)? paid\s+$A\s+to\s+$M$END"""),
        pattern("""$A\s+paid\s+to\s+$M$END"""),
        pattern("""\bpayment of\s+$A\s+to\s+$M$END"""),
        // Title = payee, body = "₹50 paid" / "Paid ₹50"
        pattern("""\bpaid\s+$A"""),
        pattern("""$A\s+paid\b"""),
    )
}

class PhonePeParser : UpiNotificationParser() {
    override val packageName = SupportedApps.PHONEPE
    override val appName = "PhonePe"
    override val appPatterns = listOf(
        pattern("""\b(?:paid|sent)\s+$A\s+(?:successfully\s+)?to\s+$M$END"""),
        pattern("""\bpayment of\s+$A\s+to\s+$M$END"""),
        pattern("""$A\s+(?:paid|sent)\s+(?:successfully\s+)?to\s+$M$END"""),
    )
}

class PaytmParser : UpiNotificationParser() {
    override val packageName = SupportedApps.PAYTM
    override val appName = "Paytm"
    override val appPatterns = listOf(
        pattern("""\bpaid\s+$A\s+(?:successfully\s+)?(?:to|at)\s+$M$END"""),
        pattern("""$A\s+paid\s+(?:successfully\s+)?(?:to|at)\s+$M$END"""),
        pattern("""\bpayment of\s+$A\s+(?:to|at)\s+$M$END"""),
    )
}

class BhimParser : UpiNotificationParser() {
    override val packageName = SupportedApps.BHIM
    override val appName = "BHIM"
    override val appPatterns = listOf(
        pattern("""\b(?:your\s+)?(?:payment|transaction|transfer)\s+of\s+$A\s+to\s+$M$END"""),
        pattern("""$A\s+(?:has been\s+)?(?:debited|sent|transferred)\b.{0,40}?\bto\s+$M$END"""),
    )
}

/** Lookup of parser strategy by package. Add a new app by adding a parser and a [SupportedApps] entry. */
class TransactionParserRegistry(parsers: List<TransactionParser>) {
    private val byPackage = parsers.associateBy { it.packageName }

    fun parserFor(packageName: String): TransactionParser? = byPackage[packageName]

    val packages: Set<String> get() = byPackage.keys

    companion object {
        fun default() = TransactionParserRegistry(
            listOf(GooglePayParser(), PhonePeParser(), PaytmParser(), BhimParser(), BankSmsParser()),
        )
    }
}

data class SupportedApp(val packageName: String, val displayName: String)

object SupportedApps {
    const val GOOGLE_PAY = "com.google.android.apps.nbu.paisa.user"
    const val PHONEPE = "com.phonepe.app"
    const val PAYTM = "net.one97.paytm"
    const val BHIM = "in.org.npci.upiapp"

    val all = listOf(
        SupportedApp(GOOGLE_PAY, "Google Pay"),
        SupportedApp(PHONEPE, "PhonePe"),
        SupportedApp(PAYTM, "Paytm"),
        SupportedApp(BHIM, "BHIM"),
    )

    val allPackages: Set<String> = all.map { it.packageName }.toSet()

    fun nameFor(packageName: String): String =
        all.firstOrNull { it.packageName == packageName }?.displayName
            ?: when (packageName) {
                com.paisapulse.domain.model.ManualSource.PACKAGE -> com.paisapulse.domain.model.ManualSource.NAME
                SmsSource.PACKAGE -> SmsSource.NAME
                else -> packageName
            }
}
