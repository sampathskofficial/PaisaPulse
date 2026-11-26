package com.paisapulse.parser

import com.paisapulse.sms.bankSmsToRaw
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** All messages below are synthetic, modelled on common Indian bank SMS shapes. */
class BankSmsParserTest {

    private val parser = BankSmsParser()
    private fun parse(sender: String, body: String) = parser.parse(bankSmsToRaw(sender, body, 1_000L))

    // ---------- sender filter ----------

    @Test fun `bank DLT headers are accepted`() {
        assertEquals("HDFC Bank", BankSenderFilter.bankName("AX-HDFCBK"))
        assertEquals("SBI", BankSenderFilter.bankName("JD-SBIUPI-S"))
        assertEquals("ICICI Bank", BankSenderFilter.bankName("VM-ICICIT-T"))
        assertEquals("Axis Bank", BankSenderFilter.bankName("axisbk"))
        assertTrue(BankSenderFilter.isBank("BZ-XYZBNK"))
    }

    @Test fun `personal, promotional and non-bank senders are rejected`() {
        assertFalse(BankSenderFilter.isBank("+919876543210"))
        assertFalse(BankSenderFilter.isBank("9876543210"))
        assertFalse(BankSenderFilter.isBank("AX-HDFCBK-P"))
        assertFalse(BankSenderFilter.isBank("VM-SWIGGY"))
        assertFalse(BankSenderFilter.isBank("AD-AMAZON-S"))
        assertFalse(BankSenderFilter.isBank("Mom"))
        assertFalse(BankSenderFilter.isBank(null))
    }

    // ---------- debits ----------

    @Test fun `HDFC UPI sent`() {
        val p = parse("AX-HDFCBK", "Sent Rs.250.00\nFrom HDFC Bank A/C *1234\nTo SWIGGY\nOn 21/11/26\nRef 431298765012\nNot You?\nCall 18002586161")
        assertEquals(NotificationKind.PAYMENT_SUCCESS, p.kind)
        assertEquals(25_000L, p.amountPaise)
        assertEquals("SWIGGY", p.merchant?.uppercase())
        assertEquals("431298765012", p.transactionRef)
        assertEquals("HDFC Bank SMS", p.sourceAppName)
        assertTrue(p.confidence >= 90)
    }

    @Test fun `SBI UPI debit with trf to`() {
        val p = parse("JD-SBIUPI-S", "Dear UPI user A/C X1234 debited by 120.0 on date 21Nov26 trf to CHAI POINT Refno 431298765013. If not u? call 1800111109. -SBI")
        assertEquals(NotificationKind.PAYMENT_SUCCESS, p.kind)
        assertEquals(12_000L, p.amountPaise)
        assertEquals("CHAI POINT", p.merchant?.uppercase())
        assertEquals("431298765013", p.transactionRef)
    }

    @Test fun `ICICI debit with payee before credited`() {
        val p = parse("VM-ICICIT", "ICICI Bank Acct XX123 debited for Rs 499.00 on 21-Nov-26; ZOMATO LTD credited. UPI:431298765014. Call 18002662 for dispute.")
        assertEquals(NotificationKind.PAYMENT_SUCCESS, p.kind)
        assertEquals(49_900L, p.amountPaise)
        assertEquals("ZOMATO LTD", p.merchant?.uppercase())
        assertEquals("431298765014", p.transactionRef)
    }

    @Test fun `Axis UPI P2M debit`() {
        val p = parse("AX-AXISBK", "INR 75.00 debited\nA/c no. XX1234\n21-11-26, 10:15:01\nUPI/P2M/431298765015/BIG BAZAAR\nNot you? SMS BLOCKUPI to 919951860002")
        assertEquals(NotificationKind.PAYMENT_SUCCESS, p.kind)
        assertEquals(7_500L, p.amountPaise)
        assertEquals("BIG BAZAAR", p.merchant?.uppercase())
        assertEquals("431298765015", p.transactionRef)
    }

    @Test fun `card spend ignores available limit`() {
        val p = parse("VM-HDFCBK", "Spent Rs.1,299.00 On HDFC Bank Card 1234 At AMAZON PAY On 2026-11-21:10:00:00. Avl Lmt Rs.48,701.00. Not You? Call 18002586161")
        assertEquals(NotificationKind.PAYMENT_SUCCESS, p.kind)
        assertEquals(129_900L, p.amountPaise)
        assertEquals("AMAZON PAY", p.merchant?.uppercase())
    }

    @Test fun `Kotak sent with balance does not take the balance`() {
        val p = parse("AD-KOTAKB", "Rs.60.00 sent to auto stand from Kotak Bank A/c X1234 on 21-11-26. UPI Ref 431298765016. Avl bal Rs.2,450.00")
        assertEquals(NotificationKind.PAYMENT_SUCCESS, p.kind)
        assertEquals(6_000L, p.amountPaise)
        assertEquals("431298765016", p.transactionRef)
    }

    // ---------- non-expenses ----------

    @Test fun `credit is incoming`() {
        val p = parse("AX-HDFCBK", "Rs.5,000.00 credited to HDFC Bank A/c XX1234 on 21-11-26 by VPA anita@okaxis (UPI 431298765017)")
        assertEquals(NotificationKind.INCOMING, p.kind)
        assertEquals(500_000L, p.amountPaise)
    }

    @Test fun `refund credit is a refund`() {
        val p = parse("VM-ICICIT", "Refund of Rs 499.00 from ZOMATO credited to your ICICI Bank Acct XX123 on 22-Nov-26.")
        assertEquals(NotificationKind.REFUND_COMPLETED, p.kind)
        assertEquals(49_900L, p.amountPaise)
    }

    @Test fun `OTP message is sensitive`() {
        val p = parse("AX-HDFCBK", "OTP for txn of Rs.2,000.00 at AMAZON on HDFC Bank card 1234 is 482913. Do not share it with anyone.")
        assertEquals(NotificationKind.SENSITIVE, p.kind)
    }

    @Test fun `mandate and due reminders are not spending`() {
        assertEquals(NotificationKind.REMINDER, parse("AX-HDFCBK", "Rs.199.00 will be debited from A/c XX1234 on 25-11-26 towards NETFLIX mandate.").kind)
        assertEquals(NotificationKind.REMINDER, parse("AX-SBICRD", "Your SBI Card bill of Rs.4,500 is due on 28-Nov-26.").kind)
    }

    @Test fun `failed debit is failed`() {
        val p = parse("AX-HDFCBK", "UPI txn of Rs.300.00 to MetroCard failed. Amount if debited will be reversed.")
        assertEquals(NotificationKind.PAYMENT_FAILED, p.kind)
    }

    @Test fun `balance-only message has no spending`() {
        val p = parse("AX-HDFCBK", "Available balance in A/c XX1234 is Rs.2,450.00 as on 21-11-26.")
        assertEquals(NotificationKind.BALANCE, p.kind)
    }

    @Test fun `unknown sender keeps generic name and lower confidence`() {
        val p = parse("BZ-XYZBNK", "Rs.40 debited from a/c XX12 to TEA STALL on 21-11-26")
        assertEquals(NotificationKind.PAYMENT_SUCCESS, p.kind)
        assertEquals(4_000L, p.amountPaise)
        assertNull(p.transactionRef)
        assertTrue(p.sourceAppName.startsWith("Bank ("))
    }
}
