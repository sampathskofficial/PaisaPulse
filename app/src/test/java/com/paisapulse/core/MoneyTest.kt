package com.paisapulse.core

import com.paisapulse.core.money.AmountParser
import com.paisapulse.core.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {

    @Test fun `formats with indian grouping`() {
        assertEquals("₹0", Money.format(0))
        assertEquals("₹500", Money.format(50_000))
        assertEquals("₹1,234.50", Money.format(1_234_50))
        assertEquals("₹1,23,456.05", Money.format(1_23_456_05))
        assertEquals("₹1,00,00,000", Money.format(1_00_00_000_00L))
        assertEquals("-₹150", Money.format(-15_000))
        assertEquals("₹50.00", Money.format(5_000, alwaysShowPaise = true))
    }

    @Test fun `parses user input in paise`() {
        assertEquals(25_000L, Money.parseUserInput("250"))
        assertEquals(25_050L, Money.parseUserInput("250.5"))
        assertEquals(1_25_075L, Money.parseUserInput("1,250.75"))
        assertNull(Money.parseUserInput("12.345"))
        assertNull(Money.parseUserInput("-5"))
        assertNull(Money.parseUserInput("abc"))
        assertNull(Money.parseUserInput(""))
    }

    @Test fun `extracts multiple currency formats`() {
        assertEquals(listOf(5_000L), AmountParser.extractAll("Paid ₹50"))
        assertEquals(listOf(5_000L), AmountParser.extractAll("Paid ₹ 50.00"))
        assertEquals(listOf(5_050L), AmountParser.extractAll("Rs.50.50 sent"))
        assertEquals(listOf(5_000L), AmountParser.extractAll("Rs 50"))
        assertEquals(listOf(1_00_000_00L), AmountParser.extractAll("INR 1,00,000"))
        assertEquals(listOf(9_900L), AmountParser.extractAll("₨99"))
        assertEquals(listOf(12_345_67L), AmountParser.extractAll("Rs12,345.67"))
        assertEquals(listOf(5_000L, 500L), AmountParser.extractAll("Paid ₹50, cashback ₹5"))
    }

    @Test fun `ignores numbers without currency marker`() {
        assertEquals(emptyList<Long>(), AmountParser.extractAll("Order 12345 delivered in 30 mins"))
        assertEquals(emptyList<Long>(), AmountParser.extractAll("Mrs 50 years"))
    }
}
