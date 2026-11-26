package com.paisapulse.core.money

import kotlin.math.abs

/**
 * Integer-paise money helpers. No floating point is ever used for amounts.
 */
object Money {

    const val PAISE_PER_RUPEE = 100L

    fun rupees(rupees: Long): Long = rupees * PAISE_PER_RUPEE

    /**
     * Formats paise as Indian Rupees using Indian digit grouping, e.g. 12345650 -> "₹1,23,456.50".
     * Paise are shown only when non-zero unless [alwaysShowPaise] is true.
     */
    fun format(paise: Long, alwaysShowPaise: Boolean = false, withSymbol: Boolean = true): String {
        val negative = paise < 0
        val absolute = abs(paise)
        val whole = absolute / PAISE_PER_RUPEE
        val fraction = absolute % PAISE_PER_RUPEE
        val sb = StringBuilder()
        if (negative) sb.append('-')
        if (withSymbol) sb.append('₹')
        sb.append(groupIndian(whole))
        if (fraction != 0L || alwaysShowPaise) {
            sb.append('.').append(fraction.toString().padStart(2, '0'))
        }
        return sb.toString()
    }

    /** Indian grouping: last three digits, then groups of two. 1234567 -> "12,34,567". */
    fun groupIndian(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val last3 = digits.takeLast(3)
        var rest = digits.dropLast(3)
        val groups = ArrayDeque<String>()
        while (rest.length > 2) {
            groups.addFirst(rest.takeLast(2))
            rest = rest.dropLast(2)
        }
        if (rest.isNotEmpty()) groups.addFirst(rest)
        return groups.joinToString(",") + "," + last3
    }

    /**
     * Parses a user-typed amount such as "250", "250.5", "1,250.75" into paise.
     * Returns null for invalid, negative or more-than-2-decimal input.
     */
    fun parseUserInput(input: String): Long? = AmountParser.parseNumber(input.trim())
}

/**
 * Extracts INR amounts from free text. Supports ₹, ₨, Rs, Rs., INR prefixes with
 * Indian or western comma grouping and up to two decimals.
 */
object AmountParser {

    private val NUMBER = Regex("""^\d[\d,]*(?:\.\d{1,2})?$""")

    /** Currency-prefixed amount; group "amount" holds the number. */
    const val AMOUNT_PATTERN = """(?:₹|\brs\.?|\binr)\s*(?<amount>\d[\d,]*(?:\.\d{1,2})?)(?!\d)"""

    private val AMOUNT_REGEX = Regex(AMOUNT_PATTERN, RegexOption.IGNORE_CASE)

    /** Parses a bare number ("1,234.50") into paise. */
    fun parseNumber(raw: String): Long? {
        if (raw.isEmpty() || !NUMBER.matches(raw)) return null
        val clean = raw.replace(",", "")
        val parts = clean.split('.')
        val whole = parts[0].toLongOrNull() ?: return null
        val fraction = when {
            parts.size == 1 -> 0L
            else -> parts[1].padEnd(2, '0').toLongOrNull() ?: return null
        }
        if (whole > Long.MAX_VALUE / 1000) return null
        return whole * Money.PAISE_PER_RUPEE + fraction
    }

    /** All currency-prefixed amounts in order of appearance, in paise. */
    fun extractAll(text: String): List<Long> =
        AMOUNT_REGEX.findAll(normalizeCurrency(text)).mapNotNull { m ->
            m.groups["amount"]?.value?.let(::parseNumber)
        }.toList()

    fun extractFirst(text: String): Long? = extractAll(text).firstOrNull()

    /** Normalises alternative rupee glyphs and whitespace used by different apps. */
    fun normalizeCurrency(text: String): String = text
        .replace('₨', '₹') // ₨
        .replace(' ', ' ')
        .replace(' ', ' ')
        .replace(' ', ' ')
}
