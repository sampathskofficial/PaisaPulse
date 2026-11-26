package com.paisapulse.parser

import com.paisapulse.testutil.Fixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {

    private val registry = TransactionParserRegistry.default()
    private fun parse(n: RawNotification) = registry.parserFor(n.packageName)!!.parse(n)

    @Test fun `google pay success extracts amount payee and upi ref`() {
        val p = parse(Fixtures.gpaySuccess)
        assertEquals(NotificationKind.PAYMENT_SUCCESS, p.kind)
        assertEquals(25_000L, p.amountPaise)
        assertEquals("Ravi Kumar", p.merchant)
        assertEquals("431298765012", p.transactionRef)
        assertTrue(p.appPatternMatched)
        assertTrue(p.confidence >= 80)
    }

    @Test fun `google pay payee in title`() {
        val p = parse(Fixtures.gpaySuccessTitlePayee)
        assertEquals(NotificationKind.PAYMENT_SUCCESS, p.kind)
        assertEquals(4_000L, p.amountPaise)
        assertEquals("Sharma Tea Stall", p.merchant)
    }

    @Test fun `phonepe success with txn id`() {
        val p = parse(Fixtures.phonepeSuccess)
        assertEquals(NotificationKind.PAYMENT_SUCCESS, p.kind)
        assertEquals(14_900L, p.amountPaise)
        assertEquals("Zomato", p.merchant)
        assertEquals("T2411211830456789012", p.transactionRef)
    }

    @Test fun `phonepe sent money`() {
        val p = parse(Fixtures.phonepeSent)
        assertEquals(NotificationKind.PAYMENT_SUCCESS, p.kind)
        assertEquals(1_00_000L, p.amountPaise)
        assertEquals("Priya S", p.merchant)
        assertEquals("432109876543", p.transactionRef)
    }

    @Test fun `phonepe pending is pending`() {
        val p = parse(Fixtures.phonepePending)
        assertEquals(NotificationKind.PAYMENT_PENDING, p.kind)
        assertEquals(22_000L, p.amountPaise)
        assertEquals("Metro Card", p.merchant)
    }

    @Test fun `paytm success`() {
        val p = parse(Fixtures.paytmSuccess)
        assertEquals(NotificationKind.PAYMENT_SUCCESS, p.kind)
        assertEquals(7_500L, p.amountPaise)
        assertEquals("Chai Point", p.merchant)
        assertEquals("433322211100", p.transactionRef)
    }

    @Test fun `paytm lakh amount with bank ref`() {
        val p = parse(Fixtures.paytmSuccessAlt)
        assertEquals(NotificationKind.PAYMENT_SUCCESS, p.kind)
        assertEquals(1_23_456_50L, p.amountPaise)
        assertEquals("Royal Furniture", p.merchant)
        assertEquals("998877665544", p.bankRef)
        assertNull("bank ref must not be duplicated as the UPI ref", p.transactionRef)
    }

    @Test fun `bhim success with vpa payee`() {
        val p = parse(Fixtures.bhimSuccess)
        assertEquals(NotificationKind.PAYMENT_SUCCESS, p.kind)
        assertEquals(50_000L, p.amountPaise)
        assertEquals("ravi@okaxis", p.merchant)
        assertEquals("412398765432", p.transactionRef)
    }

    @Test fun `failed declined incoming request cashback promo reminder balance otp are classified`() {
        assertEquals(NotificationKind.PAYMENT_FAILED, parse(Fixtures.phonepeFailed).kind)
        assertEquals(NotificationKind.PAYMENT_FAILED, parse(Fixtures.bhimDeclined).kind)
        assertEquals(NotificationKind.INCOMING, parse(Fixtures.gpayIncoming).kind)
        assertEquals(NotificationKind.INCOMING, parse(Fixtures.phonepeIncoming).kind)
        assertEquals(NotificationKind.REQUEST, parse(Fixtures.gpayRequest).kind)
        assertEquals(NotificationKind.CASHBACK, parse(Fixtures.gpayCashback).kind)
        assertEquals(NotificationKind.PROMOTIONAL, parse(Fixtures.gpayPromo).kind)
        assertEquals(NotificationKind.REMINDER, parse(Fixtures.paytmReminder).kind)
        assertEquals(NotificationKind.BALANCE, parse(Fixtures.phonepeBalance).kind)
        assertEquals(NotificationKind.SENSITIVE, parse(Fixtures.paytmOtp).kind)
    }

    @Test fun `refund detected with source merchant`() {
        val p = parse(Fixtures.phonepeRefund)
        assertEquals(NotificationKind.REFUND_COMPLETED, p.kind)
        assertEquals(14_900L, p.amountPaise)
        assertEquals("Zomato", p.merchant)
    }

    @Test fun `missing amount yields null amount`() {
        val p = parse(Fixtures.missingAmount)
        assertEquals(NotificationKind.PAYMENT_SUCCESS, p.kind)
        assertNull(p.amountPaise)
    }

    @Test fun `unknown merchant yields null merchant`() {
        val p = parse(Fixtures.unknownMerchant)
        assertEquals(9_900L, p.amountPaise)
        assertNull(p.merchant)
    }

    @Test fun `alternative currency formats`() {
        assertEquals(6_000L, parse(Fixtures.rupeeSymbolVariant).amountPaise)
        assertEquals(2_49_999L, parse(Fixtures.inrFormat).amountPaise)
        assertEquals("Croma Store", parse(Fixtures.inrFormat).merchant)
    }

    @Test fun `garbage text does not crash and is unknown`() {
        val p = parse(Fixtures.garbage)
        assertEquals(NotificationKind.UNKNOWN, p.kind)
    }

    @Test fun `unsupported package has no parser`() {
        assertNull(registry.parserFor(Fixtures.unrelatedPackage.packageName))
    }
}
