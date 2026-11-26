package com.paisapulse.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpiTextAnalyzerTest {

    private fun kind(s: String) = UpiTextAnalyzer.classify(UpiTextAnalyzer.normalize(s))

    @Test fun `payment with cashback mention is still a payment`() {
        assertEquals(NotificationKind.PAYMENT_SUCCESS, kind("You paid ₹50 to Cafe Mocha and won ₹5 cashback"))
    }

    @Test fun `cashback only is cashback`() {
        assertEquals(NotificationKind.CASHBACK, kind("₹10 cashback credited to your account"))
    }

    @Test fun `future refund wording is not a completed refund`() {
        assertEquals(NotificationKind.PAYMENT_FAILED, kind("Payment of ₹50 failed. Amount will be refunded"))
        assertEquals(NotificationKind.REFUND_PENDING, kind("Refund of ₹50 initiated for your order"))
    }

    @Test fun `reversal is a completed refund`() {
        assertEquals(NotificationKind.REFUND_COMPLETED, kind("₹120 has been reversed to your account"))
    }

    @Test fun `collect request is a request not a payment`() {
        assertEquals(NotificationKind.REQUEST, kind("Swiggy has sent you a request of ₹300"))
    }

    @Test fun `cancelled payment is failed`() {
        assertEquals(NotificationKind.PAYMENT_FAILED, kind("Your payment of ₹99 to Ola was cancelled"))
    }

    @Test fun `upi pin text is sensitive`() {
        assertEquals(NotificationKind.SENSITIVE, kind("Enter UPI PIN to pay ₹200"))
    }

    @Test fun `debited is confirmed outgoing`() {
        assertEquals(NotificationKind.PAYMENT_SUCCESS, kind("₹1,500 debited from your account to Landlord"))
    }

    @Test fun `references are extracted`() {
        assertEquals("123456789012" to null, UpiTextAnalyzer.extractReferences("UTR: 123456789012"))
        assertEquals("432109876543" to null, UpiTextAnalyzer.extractReferences("Paid ₹10 · 432109876543"))
        assertEquals(null to null, UpiTextAnalyzer.extractReferences("Ref ABCDEFGH"))
    }

    @Test fun `merchant key normalisation`() {
        assertEquals("swiggy", UpiTextAnalyzer.merchantKey("swiggy@icici"))
        assertEquals("swiggyltd", UpiTextAnalyzer.merchantKey("Swiggy Ltd."))
        assertEquals("", UpiTextAnalyzer.merchantKey(null))
    }

    @Test fun `payee stops before status words`() {
        assertEquals("Metro Card", UpiTextAnalyzer.extractMerchant("Payment of ₹220 to Metro Card failed"))
        assertEquals("Kiran Stores", UpiTextAnalyzer.extractMerchant("₹300 to Kiran Stores declined by bank"))
    }

    @Test fun `generic payee words are rejected`() {
        assertNull(UpiTextAnalyzer.cleanMerchant("your bank account"))
        assertNull(UpiTextAnalyzer.cleanMerchant(" "))
    }
}
