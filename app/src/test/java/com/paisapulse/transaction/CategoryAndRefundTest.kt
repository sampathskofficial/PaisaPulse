package com.paisapulse.transaction

import com.paisapulse.domain.model.Category
import com.paisapulse.domain.model.TxStatus
import com.paisapulse.domain.model.TxType
import com.paisapulse.testutil.Fixtures.T0
import com.paisapulse.testutil.tx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoryClassifierTest {
    private val c = CategoryClassifier()

    @Test fun `known merchants map to categories`() {
        assertEquals(Category.FOOD, c.classify("Zomato"))
        assertEquals(Category.FOOD, c.classify("swiggy@icici"))
        assertEquals(Category.GROCERIES, c.classify("Blinkit"))
        assertEquals(Category.TRANSPORT, c.classify("Uber India"))
        assertEquals(Category.SHOPPING, c.classify("Croma Store"))
        assertEquals(Category.BILLS, c.classify("BESCOM Electricity"))
        assertEquals(Category.ENTERTAINMENT, c.classify("BookMyShow"))
        assertEquals(Category.HEALTH, c.classify("Apollo Pharmacy"))
        assertEquals(Category.EDUCATION, c.classify("Udemy"))
        assertEquals(Category.TRAVEL, c.classify("IRCTC"))
    }

    @Test fun `unknown or ambiguous merchants are other`() {
        assertEquals(Category.OTHER, c.classify("Ravi Kumar"))
        assertEquals(Category.OTHER, c.classify(null))
        assertEquals(Category.OTHER, c.classify(""))
        // one Food keyword and one Health keyword -> tie -> Other
        assertEquals(Category.OTHER, c.classify("Cafe Clinic"))
    }

    @Test fun `keywords match whole words only`() {
        assertEquals(Category.OTHER, c.classify("Olaf Gifts")) // must not match "ola"
    }
}

class RefundMatcherTest {
    private val m = RefundMatcher()

    @Test fun `matches unique same payee same amount payment`() {
        val original = tx(id = 1, amountRupees = 149, timestamp = T0, merchant = "Zomato")
        val other = tx(id = 2, amountRupees = 149, timestamp = T0, merchant = "Swiggy")
        val refund = tx(amountRupees = 149, timestamp = T0 + 86_400_000, merchant = "Zomato", type = TxType.REFUND, status = TxStatus.PENDING)
        assertEquals(original, m.findOriginal(refund, listOf(original, other)))
    }

    @Test fun `ambiguous candidates are not matched`() {
        val a = tx(id = 1, amountRupees = 149, timestamp = T0, merchant = "Zomato")
        val b = tx(id = 2, amountRupees = 149, timestamp = T0 + 1000, merchant = "Zomato")
        val refund = tx(amountRupees = 149, timestamp = T0 + 5000, merchant = "Zomato", type = TxType.REFUND)
        assertNull(m.findOriginal(refund, listOf(a, b)))
    }

    @Test fun `reference match wins and supports partial refunds`() {
        val a = tx(id = 1, amountRupees = 500, timestamp = T0, merchant = "Myntra", ref = "412398765432")
        val refund = tx(amountRupees = 200, timestamp = T0 + 5000, merchant = "Myntra", type = TxType.REFUND, ref = "412398765432")
        assertEquals(a, m.findOriginal(refund, listOf(a)))
    }

    @Test fun `already refunded amount is respected`() {
        val a = tx(id = 1, amountRupees = 100, timestamp = T0, merchant = "X", ref = "412398765432")
        val refund = tx(amountRupees = 100, timestamp = T0 + 5000, merchant = "X", type = TxType.REFUND, ref = "412398765432")
        assertNull(m.findOriginal(refund, listOf(a), alreadyRefunded = mapOf(1L to 50_00L)))
    }

    @Test fun `refund before payment or unknown payee is not matched`() {
        val a = tx(id = 1, amountRupees = 100, timestamp = T0 + 10_000, merchant = "X")
        assertNull(m.findOriginal(tx(amountRupees = 100, timestamp = T0, merchant = "X", type = TxType.REFUND), listOf(a)))
        assertNull(m.findOriginal(tx(amountRupees = 100, timestamp = T0 + 20_000, merchant = "", type = TxType.REFUND), listOf(a)))
    }
}
